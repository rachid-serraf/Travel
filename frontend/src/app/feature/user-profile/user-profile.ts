import { Component, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { getApiErrorMessage } from '../../core/payments/payment-method-error';
import {
  PaymentMethod,
  PaymentMethodService,
  PaymentProvider,
} from '../../core/payments/payment-method.service';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';

@Component({
  selector: 'app-user-profile',
  imports: [AppShellComponent],
  templateUrl: './user-profile.html',
  styleUrl: './user-profile.scss',
})
export class UserProfileComponent {
  private readonly auth = inject(AuthService);
  private readonly paymentMethodService = inject(PaymentMethodService);

  readonly saveLabel = signal('Save changes');
  readonly paymentUserId = signal(this.auth.currentUser()?.id ?? '');
  readonly paymentMethods = signal<readonly PaymentMethod[]>([]);
  readonly loadingPayments = signal(false);
  readonly paymentsError = signal<string | null>(null);

  constructor() {
    const userId = this.paymentUserId().trim();
    if (userId) {
      this.loadPaymentMethods(userId);
    } else {
      this.paymentsError.set('Sign in as an admin to load payment methods.');
    }
  }

  saveProfile(): void {
    this.saveLabel.set('Saved');
    setTimeout(() => this.saveLabel.set('Save changes'), 1500);
  }

  retryPayments(): void {
    const userId = this.paymentUserId().trim();
    if (!userId) {
      this.paymentsError.set('Sign in as an admin to load payment methods.');
      return;
    }
    this.loadPaymentMethods(userId);
  }

  providerIcon(provider: PaymentProvider): string {
    return provider === 'STRIPE' ? 'credit_card' : 'account_balance_wallet';
  }

  private loadPaymentMethods(userId: string): void {
    this.loadingPayments.set(true);
    this.paymentsError.set(null);
    this.paymentMethodService
      .listByUser(userId)
      .pipe(finalize(() => this.loadingPayments.set(false)))
      .subscribe({
        next: (methods) => this.paymentMethods.set(methods),
        error: (error: unknown) => {
          this.paymentMethods.set([]);
          this.paymentsError.set(getApiErrorMessage(error, 'Could not load payment methods.'));
        },
      });
  }
}
