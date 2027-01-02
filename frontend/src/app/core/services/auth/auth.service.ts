import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, shareReplay, tap, throwError } from 'rxjs';

export type Role = 'ADMIN' | 'MANAGER' | 'TRAVELER';
export type Gender = 'FEMALE' | 'MALE';

export interface LoginCredentials {
  username: string;
  password: string;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  userId: string;
  username: string;
  role: Role;
  gender: Gender;
  email: string | null;
}

export interface AuthUser {
  id: string;
  username: string;
  role: Role;
  gender: Gender;
  email: string | null;
  expiresAt: number;
}

interface JwtPayload {
  sub?: string;
  username?: string;
  role?: Role;
  gender?: Gender;
  email?: string;
  exp?: number;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly accessTokenStorageKey = 'accessToken';
  private readonly http = inject(HttpClient);
  private readonly accessTokenSignal = signal<string | null>(null);
  private readonly refreshTokenSignal = signal<string | null>(null);
  private readonly userSignal = signal<AuthUser | null>(null);
  private refreshInFlight$?: Observable<TokenResponse>;

  readonly accessToken = this.accessTokenSignal.asReadonly();
  readonly refreshToken = this.refreshTokenSignal.asReadonly();
  readonly currentUser = this.userSignal.asReadonly();
  readonly isAdmin = computed(() => this.userSignal()?.role === 'ADMIN');

  constructor() {
    this.accessTokenSignal.set(this.restoreAccessToken());
  }

  login(credentials: LoginCredentials): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>('/api/auth/login', credentials)
      .pipe(tap((response) => this.setSession(response)));
  }

  refresh(): Observable<TokenResponse> {
    const refreshToken = this.refreshTokenSignal();
    if (!refreshToken) {
      return throwError(() => new Error('No refresh token available'));
    }
    if (!this.refreshInFlight$) {
      this.refreshInFlight$ = this.http
        .post<TokenResponse>('/api/auth/refresh', { refreshToken })
        .pipe(
          tap((response) => this.setSession(response)),
          finalize(() => (this.refreshInFlight$ = undefined)),
          shareReplay(1),
        );
    }
    return this.refreshInFlight$;
  }

  logout(): Observable<void> {
    const refreshToken = this.refreshTokenSignal();
    const request = refreshToken
      ? this.http.post<void>('/api/auth/logout', { refreshToken })
      : of(void 0);
    return request.pipe(
      catchError(() => of(void 0)),
      finalize(() => this.clear()),
      map(() => void 0),
    );
  }

  clear(): void {
    this.accessTokenSignal.set(null);
    this.refreshTokenSignal.set(null);
    this.userSignal.set(null);
    localStorage.removeItem(this.accessTokenStorageKey);
  }

  isAuthenticated(): boolean {
    const token = this.accessTokenSignal();
    const user = this.userSignal();
    return !!token && !!user && user.expiresAt > Date.now();
  }

  hasRole(role: Role): boolean {
    return this.isAuthenticated() && this.userSignal()?.role === role;
  }

  private setSession(response: TokenResponse): void {
    const payload = decodeJwtPayload(response.accessToken);
    const expiresAt = payload.exp ? payload.exp * 1000 : Date.now() + response.expiresIn * 1000;
    this.accessTokenSignal.set(response.accessToken);
    localStorage.setItem(this.accessTokenStorageKey, response.accessToken);
    this.refreshTokenSignal.set(response.refreshToken);
    this.userSignal.set({
      id: payload.sub ?? response.userId,
      username: payload.username ?? response.username,
      role: payload.role ?? response.role,
      gender: payload.gender ?? response.gender,
      email: payload.email ?? response.email,
      expiresAt,
    });
  }

  private restoreAccessToken(): string | null {
    const token = localStorage.getItem(this.accessTokenStorageKey);
    if (!token) {
      return null;
    }

    const payload = decodeJwtPayload(token);
    if (!payload.exp || payload.exp * 1000 <= Date.now()) {
      localStorage.removeItem(this.accessTokenStorageKey);
      return null;
    }

    if (payload.sub && payload.username && payload.role) {
      this.userSignal.set({
        id: payload.sub,
        username: payload.username,
        role: payload.role,
        gender: payload.gender ?? 'FEMALE',
        email: payload.email ?? null,
        expiresAt: payload.exp * 1000,
      });
    }
    return token;
  }
}

export function decodeJwtPayload(token: string): JwtPayload {
  try {
    const parts = token.split('.');
    if (parts.length < 2) {
      return {};
    }
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0));
    return JSON.parse(new TextDecoder().decode(bytes)) as JwtPayload;
  } catch {
    return {};
  }
}
