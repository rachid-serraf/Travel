import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/services/auth/auth.service';
import { ToastService } from '../../core/services/notifications/toast.service';
import { BrandLogoComponent } from '../../shared/components/brand-logo/brand-logo';

@Component({
  selector: 'app-admin-auth',
  imports: [BrandLogoComponent, ReactiveFormsModule],
  templateUrl: './admin-auth.html',
  styleUrl: './admin-auth.scss',
})
export class AdminAuthComponent {
  private readonly formBuilder = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toast = inject(ToastService);

  readonly showPassword = signal(false);
  readonly submitting = signal(false);
  readonly form = this.formBuilder.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  togglePassword(): void {
    this.showPassword.update((visible) => !visible);
  }

  signIn(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.auth
      .login(this.form.getRawValue())
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: () => {
          this.toast.showSuccess('Signed in successfully. Welcome back.');
          const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
          const destination =
            returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('//')
              ? returnUrl
              : '/dashboard';
          void this.router.navigateByUrl(destination);
        },
        error: (error: HttpErrorResponse) => {
          console.log(error)
          this.toast.showError(
            error.status === 0
              ? 'Unable to reach the server. Check your connection and try again.'
              : error.status === 401
                ? 'The email or password is incorrect.'
                : error.error?.message ?? 'Sign in failed. Please try again.',
          );
        },
      });
  }
}
