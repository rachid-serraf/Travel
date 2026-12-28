import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  template: `
    <main class="login-page">
      <section class="login-card" aria-labelledby="login-title">
        <p class="eyebrow">Travel Admin</p>
        <h1 id="login-title">Sign in</h1>
        <p class="subtitle">Use your administrator account to access the dashboard.</p>

        <form [formGroup]="loginForm" (ngSubmit)="submit()" novalidate>
          <label for="username">Username</label>
          <input
            id="username"
            type="text"
            formControlName="username"
            autocomplete="username"
            [attr.aria-invalid]="loginForm.controls.username.touched && loginForm.controls.username.invalid"
          />
          @if (loginForm.controls.username.touched && loginForm.controls.username.invalid) {
            <small class="field-error">Username is required.</small>
          }

          <label for="password">Password</label>
          <input
            id="password"
            type="password"
            formControlName="password"
            autocomplete="current-password"
            [attr.aria-invalid]="loginForm.controls.password.touched && loginForm.controls.password.invalid"
          />
          @if (loginForm.controls.password.touched && loginForm.controls.password.invalid) {
            <small class="field-error">Password is required.</small>
          }

          @if (errorMessage()) {
            <p class="form-error" role="alert">{{ errorMessage() }}</p>
          }

          <button type="submit" [disabled]="loading()">
            {{ loading() ? 'Signing in...' : 'Sign in' }}
          </button>
        </form>
      </section>
    </main>
  `,
  styles: [
    `
      .login-page {
        min-height: 100vh;
        display: grid;
        place-items: center;
        padding: 1.5rem;
        background: linear-gradient(135deg, #eff6ff 0%, #f8fafc 55%, #ecfeff 100%);
      }
      .login-card {
        width: min(100%, 400px);
        padding: 2rem;
        border-radius: 1rem;
        background: #fff;
        box-shadow: 0 20px 50px rgba(15, 23, 42, 0.12);
      }
      .eyebrow {
        margin: 0 0 0.5rem;
        font-size: 0.75rem;
        font-weight: 700;
        letter-spacing: 0.12em;
        text-transform: uppercase;
        color: #2563eb;
      }
      h1 {
        margin: 0;
        font-size: 1.75rem;
        color: #0f172a;
      }
      .subtitle {
        margin: 0.5rem 0 1.5rem;
        color: #64748b;
        font-size: 0.9rem;
      }
      form {
        display: grid;
        gap: 0.45rem;
      }
      label {
        margin-top: 0.5rem;
        font-size: 0.85rem;
        font-weight: 600;
        color: #334155;
      }
      input {
        width: 100%;
        box-sizing: border-box;
        padding: 0.7rem 0.8rem;
        border: 1px solid #cbd5e1;
        border-radius: 0.55rem;
        font: inherit;
      }
      input:focus {
        outline: 2px solid #93c5fd;
        border-color: #2563eb;
      }
      .field-error,
      .form-error {
        color: #b91c1c;
        font-size: 0.8rem;
      }
      .form-error {
        margin: 0.5rem 0 0;
        padding: 0.6rem 0.75rem;
        border-radius: 0.5rem;
        background: #fef2f2;
      }
      button {
        margin-top: 1rem;
        padding: 0.75rem 1rem;
        border: 0;
        border-radius: 0.55rem;
        background: #2563eb;
        color: #fff;
        font: inherit;
        font-weight: 600;
        cursor: pointer;
      }
      button:disabled {
        opacity: 0.65;
        cursor: wait;
      }
    `,
  ],
})
export class LoginComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly loginForm = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  submit(): void {
    if (this.loginForm.invalid) {
      this.loginForm.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.errorMessage.set(null);
    this.auth.login(this.loginForm.getRawValue()).subscribe({
      next: () => {
        this.loading.set(false);
        const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
        const target = returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('//')
          ? returnUrl
          : '/dashboard';
        void this.router.navigateByUrl(target);
      },
      error: (error: { status?: number }) => {
        this.loading.set(false);
        if (error.status === 429) {
          this.errorMessage.set('Too many login attempts. Please wait and try again.');
        } else if (error.status === 401 || error.status === 403) {
          this.errorMessage.set('Invalid username or password, or the account is disabled.');
        } else {
          this.errorMessage.set('Unable to sign in right now. Please try again.');
        }
      },
    });
  }
}
