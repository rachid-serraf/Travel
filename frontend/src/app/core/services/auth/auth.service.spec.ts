import {
  HttpClient,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { authInterceptor } from '../../interceptor/auth.interceptor';
import { AuthService, decodeJwtPayload, TokenResponse } from './auth.service';

function tokenFor(payload: Record<string, unknown> = {}): string {
  return tokenWith({
    sub: 'user-1',
    username: 'admin',
    role: 'ADMIN',
    gender: 'MALE',
    email: 'admin@example.com',
    exp: Math.floor(Date.now() / 1000) + 900,
    ...payload,
  });
}

function responseFor(
  accessToken: string,
  overrides: Partial<TokenResponse> = {},
): TokenResponse {
  return {
    accessToken,
    refreshToken: 'refresh-1',
    tokenType: 'Bearer',
    expiresIn: 900,
    userId: 'user-1',
    username: 'admin',
    role: 'ADMIN',
    gender: 'MALE',
    email: 'admin@example.com',
    ...overrides,
  };
}

function tokenWith(payload: Record<string, unknown>): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode(payload)}.signature`;
}

describe('AuthService and authInterceptor', () => {
  let auth: AuthService;
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  function signIn(overrides: Partial<TokenResponse> = {}): TokenResponse {
    const response = responseFor(tokenFor(), overrides);
    auth.login({ username: 'admin', password: 'secret' }).subscribe();
    controller.expectOne('/api/auth/login').flush(response);
    return response;
  }

  it('keeps the access token in memory after login', () => {
    const accessToken = tokenWith({
      sub: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      gender: 'MALE',
      email: 'admin@example.com',
      exp: Math.floor(Date.now() / 1000) + 900,
    });
    const response: TokenResponse = {
      accessToken,
      refreshToken: 'refresh-1',
      tokenType: 'Bearer',
      expiresIn: 900,
      userId: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      gender: 'MALE',
      email: 'admin@example.com',
    };

    auth.login({ username: 'admin', password: 'secret' }).subscribe();

    const request = controller.expectOne('/api/auth/login');
    expect(request.request.method).toBe('POST');
    request.flush(response);

    expect(auth.accessToken()).toBe(accessToken);
    expect(auth.refreshToken()).toBe('refresh-1');
    expect(auth.currentUser()?.username).toBe('admin');
    expect(auth.isAdmin()).toBe(true);
    expect(auth.isAuthenticated()).toBe(true);
    expect(localStorage.getItem('accessToken')).toBe(accessToken);
  });

  it('adds the bearer token to protected API requests', () => {
    const accessToken = tokenWith({
      sub: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      exp: Math.floor(Date.now() / 1000) + 900,
    });
    auth
      .login({ username: 'admin', password: 'secret' })
      .subscribe();
    controller.expectOne('/api/auth/login').flush({
      accessToken,
      refreshToken: 'refresh-1',
      tokenType: 'Bearer',
      expiresIn: 900,
      userId: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      gender: 'MALE',
      email: 'admin@example.com',
    } satisfies TokenResponse);

    http.get('/api/users').subscribe();
    const protectedRequest = controller.expectOne('/api/users');
    expect(protectedRequest.request.headers.get('Authorization')).toBe(`Bearer ${accessToken}`);
    protectedRequest.flush([]);
  });

  it('clears the session after logout', () => {
    const accessToken = tokenWith({
      sub: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      exp: Math.floor(Date.now() / 1000) + 900,
    });
    auth.login({ username: 'admin', password: 'secret' }).subscribe();
    controller.expectOne('/api/auth/login').flush({
      accessToken,
      refreshToken: 'refresh-1',
      tokenType: 'Bearer',
      expiresIn: 900,
      userId: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      gender: 'MALE',
      email: 'admin@example.com',
    } satisfies TokenResponse);

    auth.logout().subscribe();
    controller.expectOne('/api/auth/logout').flush(null);

    expect(auth.accessToken()).toBeNull();
    expect(auth.refreshToken()).toBeNull();
    expect(auth.currentUser()).toBeNull();
  });

  it('falls back to response metadata for tokens without readable claims', () => {
    const before = Date.now();
    auth.login({ username: 'alice', password: 'secret' }).subscribe();

    controller.expectOne('/api/auth/login').flush(
      responseFor('opaque-token', {
        userId: 'user-2',
        username: 'alice',
        role: 'TRAVELER',
        expiresIn: 60,
      }),
    );

    expect(auth.currentUser()?.id).toBe('user-2');
    expect(auth.currentUser()?.username).toBe('alice');
    expect(auth.currentUser()?.role).toBe('TRAVELER');
    expect(auth.currentUser()!.expiresAt).toBeGreaterThanOrEqual(before + 60_000);
    expect(auth.isAdmin()).toBe(false);
    expect(auth.hasRole('TRAVELER')).toBe(true);
    expect(auth.hasRole('ADMIN')).toBe(false);
  });

  it('returns an empty payload for malformed JWT tokens', () => {
    expect(decodeJwtPayload('not-a-jwt')).toEqual({});
    expect(decodeJwtPayload('header.invalid!base64.signature')).toEqual({});
    expect(decodeJwtPayload(tokenWith({ sub: 'user-9', role: 'MANAGER', exp: 123 }))).toEqual({
      sub: 'user-9',
      role: 'MANAGER',
      exp: 123,
    });
  });

  it('errors when refreshing without a refresh token', () => {
    let error: Error | undefined;
    auth.refresh().subscribe({
      error: (err: unknown) => {
        error = err as Error;
      },
    });

    expect(error?.message).toBe('No refresh token available');
  });

  it('shares an in-flight refresh and resets it after completion', () => {
    signIn();
    const refreshedToken = tokenFor({ exp: Math.floor(Date.now() / 1000) + 1800 });
    const refreshed = responseFor(refreshedToken, { refreshToken: 'refresh-2' });
    const results: TokenResponse[] = [];

    auth.refresh().subscribe((response) => results.push(response));
    auth.refresh().subscribe((response) => results.push(response));

    const request = controller.expectOne('/api/auth/refresh');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ refreshToken: 'refresh-1' });
    request.flush(refreshed);

    expect(results.length).toBe(2);
    expect(auth.accessToken()).toBe(refreshedToken);
    expect(auth.refreshToken()).toBe('refresh-2');

    auth.refresh().subscribe();
    const nextRequest = controller.expectOne('/api/auth/refresh');
    expect(nextRequest.request.body).toEqual({ refreshToken: 'refresh-2' });
    nextRequest.flush(responseFor(tokenFor(), { refreshToken: 'refresh-3' }));
    expect(auth.refreshToken()).toBe('refresh-3');
  });

  it('logout clears local state and skips HTTP without a refresh token', () => {
    let completed = false;
    auth.logout().subscribe({ complete: () => (completed = true) });

    expect(completed).toBe(true);
    controller.expectNone('/api/auth/logout');
    expect(auth.accessToken()).toBeNull();
    expect(auth.refreshToken()).toBeNull();
    expect(auth.currentUser()).toBeNull();
  });

  it('logout clears local state when the logout request fails', () => {
    signIn();
    let completed = false;

    auth.logout().subscribe({ complete: () => (completed = true) });
    const request = controller.expectOne('/api/auth/logout');
    request.flush(null, { status: 500, statusText: 'Server Error' });

    expect(completed).toBe(true);
    expect(auth.accessToken()).toBeNull();
    expect(auth.refreshToken()).toBeNull();
    expect(auth.currentUser()).toBeNull();
  });

  it('reports unauthenticated and rejects roles for expired tokens', () => {
    const expired = tokenWith({
      sub: 'user-1',
      username: 'admin',
      role: 'ADMIN',
      exp: Math.floor(Date.now() / 1000) - 10,
    });
    signIn({ accessToken: expired });

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.hasRole('ADMIN')).toBe(false);
  });

  it('passes through non-API and auth requests without Authorization', () => {
    http.post('/api/auth/login', {}).subscribe();
    const authRequest = controller.expectOne('/api/auth/login');
    expect(authRequest.request.headers.has('Authorization')).toBe(false);
    authRequest.flush(null);

    http.get('/assets/config.json').subscribe();
    const assetRequest = controller.expectOne('/assets/config.json');
    expect(assetRequest.request.headers.has('Authorization')).toBe(false);
    assetRequest.flush({});
  });

  it('does not add Authorization when there is no access token', () => {
    http.get('/api/users').subscribe();
    const request = controller.expectOne('/api/users');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
  });

  it('rethrows non-401 errors without refreshing or redirecting', () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    let status: number | undefined;

    http.get('/api/users').subscribe({
      error: (error: HttpErrorResponse) => (status = error.status),
    });
    const request = controller.expectOne('/api/users');
    request.flush(null, { status: 500, statusText: 'Server Error' });

    expect(status).toBe(500);
    expect(navigate).not.toHaveBeenCalled();
    controller.expectNone('/api/auth/refresh');
  });

  it('clears session and redirects on 401 without a refresh token', () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    let status: number | undefined;

    http.get('/api/users').subscribe({
      error: (error: HttpErrorResponse) => (status = error.status),
    });
    const request = controller.expectOne('/api/users');
    request.flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(status).toBe(401);
    expect(auth.accessToken()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });

  it('refreshes the token and retries the original request after 401', () => {
    signIn();
    const newToken = tokenFor({ exp: Math.floor(Date.now() / 1000) + 1800 });
    let users: unknown[] | undefined;

    http.get<unknown[]>('/api/users').subscribe((data) => (users = data));
    const first = controller.expectOne('/api/users');
    expect(first.request.headers.get('Authorization')).toBe(`Bearer ${auth.accessToken()}`);
    first.flush(null, { status: 401, statusText: 'Unauthorized' });

    const refresh = controller.expectOne('/api/auth/refresh');
    expect(refresh.request.body).toEqual({ refreshToken: 'refresh-1' });
    refresh.flush(responseFor(newToken, { refreshToken: 'refresh-2' }));

    const retry = controller.expectOne('/api/users');
    expect(retry.request.headers.get('Authorization')).toBe(`Bearer ${newToken}`);
    retry.flush([{ id: 'u1' }]);

    expect(users).toEqual([{ id: 'u1' }]);
    expect(auth.refreshToken()).toBe('refresh-2');
  });

  it('clears session and redirects when refresh fails', () => {
    signIn();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    let status: number | undefined;

    http.get('/api/users').subscribe({
      error: (error: HttpErrorResponse) => (status = error.status),
    });
    controller.expectOne('/api/users').flush(null, {
      status: 401,
      statusText: 'Unauthorized',
    });
    controller.expectOne('/api/auth/refresh').flush(null, {
      status: 401,
      statusText: 'Unauthorized',
    });

    expect(status).toBe(401);
    expect(auth.accessToken()).toBeNull();
    expect(auth.refreshToken()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });

  it('clears session and redirects when a retried request fails', () => {
    signIn();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const newToken = tokenFor({ exp: Math.floor(Date.now() / 1000) + 1800 });
    let status: number | undefined;

    http.get('/api/users').subscribe({
      error: (error: HttpErrorResponse) => (status = error.status),
    });
    controller.expectOne('/api/users').flush(null, {
      status: 401,
      statusText: 'Unauthorized',
    });
    controller
      .expectOne('/api/auth/refresh')
      .flush(responseFor(newToken, { refreshToken: 'refresh-2' }));
    const retry = controller.expectOne('/api/users');
    expect(retry.request.headers.get('Authorization')).toBe(`Bearer ${newToken}`);
    retry.flush(null, { status: 403, statusText: 'Forbidden' });

    expect(status).toBe(403);
    expect(auth.accessToken()).toBeNull();
    expect(navigate).toHaveBeenCalledWith(['/login']);
  });
});
