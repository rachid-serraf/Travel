import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { AuthService, TokenResponse } from './auth.service';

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

  it('keeps the access token in memory after login', () => {
    const accessToken = tokenWith({
      sub: 'user-1',
      username: 'admin',
      role: 'ADMIN',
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
    expect(localStorage.length).toBe(0);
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
    } satisfies TokenResponse);

    auth.logout().subscribe();
    controller.expectOne('/api/auth/logout').flush(null);

    expect(auth.accessToken()).toBeNull();
    expect(auth.refreshToken()).toBeNull();
    expect(auth.currentUser()).toBeNull();
  });
});
