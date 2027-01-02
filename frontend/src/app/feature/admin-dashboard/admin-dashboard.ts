import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { getApiErrorMessage } from '../../core/payments/payment-method-error';
import {
  PaymentMethod,
  PaymentMethodService,
  PaymentProvider,
} from '../../core/payments/payment-method.service';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

type EntityTab = 'users' | 'travels' | 'payments';

interface EntityTabConfig {
  key: EntityTab;
  label: string;
  icon: string;
  actionLabel: string;
}

interface Metric {
  label: string;
  value: string;
  subtitle: string;
  tone: 'primary' | 'muted';
}

interface UserRow {
  name: string;
  email: string;
  role: 'Admin' | 'Traveler';
  trips: string;
  payments: string;
  cascade: string;
}

interface TravelRow {
  route: string;
  traveler: string;
  dates: string;
  duration: string;
  activities: string;
  stay: string;
  transport: string;
  cascade: string;
}

interface ModalState {
  title: string;
  body: string;
  destructive: boolean;
}

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

@Component({
  selector: 'app-admin-dashboard',
  imports: [AppShellComponent, PageHeaderComponent, ReactiveFormsModule],
  templateUrl: './admin-dashboard.html',
  styleUrl: './admin-dashboard.scss',
})
export class AdminDashboardComponent {
  private readonly paymentMethodService = inject(PaymentMethodService);
  private readonly auth = inject(AuthService);
  private readonly fb = inject(FormBuilder).nonNullable;
  private loadedPaymentUserId: string | null = null;

  readonly tabs: readonly EntityTabConfig[] = [
    { key: 'users', label: 'Users & Travelers', icon: 'group', actionLabel: 'Add user' },
    { key: 'travels', label: 'Travels', icon: 'flight_takeoff', actionLabel: 'Add travel' },
    {
      key: 'payments',
      label: 'Payment Methods',
      icon: 'credit_card',
      actionLabel: 'Add payment method',
    },
  ];

  readonly activeTab = signal<EntityTab>('users');
  readonly activeTabConfig = computed<EntityTabConfig>(
    () => this.tabs.find((tab) => tab.key === this.activeTab()) ?? this.tabs[0]!,
  );
  readonly modal = signal<ModalState | null>(null);

  readonly paymentUserId = signal(this.auth.currentUser()?.id ?? '');
  readonly paymentMethods = signal<readonly PaymentMethod[]>([]);
  readonly loadingPayments = signal(false);
  readonly paymentError = signal<string | null>(null);
  readonly paymentDialogOpen = signal(false);
  readonly editingPayment = signal<PaymentMethod | null>(null);
  readonly savingPayment = signal(false);
  readonly paymentFormError = signal<string | null>(null);
  readonly pendingDeletePayment = signal<PaymentMethod | null>(null);
  readonly deletingPayment = signal(false);
  readonly deletePaymentError = signal<string | null>(null);
  readonly settingDefaultId = signal<string | null>(null);

  readonly paymentForm = this.fb.group({
    userId: ['', [Validators.required, Validators.pattern(UUID_PATTERN)]],
    provider: ['STRIPE' as PaymentProvider, Validators.required],
    providerMethodId: ['', [Validators.required, Validators.maxLength(255)]],
    label: ['', Validators.maxLength(150)],
    default: [false],
  });

  readonly metrics = computed<readonly Metric[]>(() => {
    const selectedUser = this.paymentUserId().trim();
    const paymentSubtitle = this.loadingPayments()
      ? 'Loading methods…'
      : selectedUser
        ? `User ${selectedUser.slice(0, 8)}…`
        : 'No user selected';
    return [
      {
        label: 'Users & Travelers',
        value: '128',
        subtitle: '4 Admins • 124 Travelers',
        tone: 'primary',
      },
      {
        label: 'Active Travels',
        value: '42',
        subtitle: '18 Destinations scheduled',
        tone: 'muted',
      },
      {
        label: 'Payment Methods',
        value: String(this.paymentMethods().length),
        subtitle: paymentSubtitle,
        tone: 'primary',
      },
      {
        label: 'Cascading Integrity',
        value: '100%',
        subtitle: '0 orphaned graph nodes',
        tone: 'muted',
      },
    ];
  });

  readonly users: readonly UserRow[] = [
    {
      name: 'Elena Rostova',
      email: 'elena.rostova@triprise.io',
      role: 'Admin',
      trips: '2 trips',
      payments: 'Stripe, PayPal',
      cascade: '2 travels and 2 payment methods in PostgreSQL & Neo4j',
    },
    {
      name: 'Marcus Vance',
      email: 'm.vance@traveler.org',
      role: 'Traveler',
      trips: '3 trips',
      payments: 'Stripe',
      cascade: '3 travels and 1 payment method in PostgreSQL & Neo4j',
    },
    {
      name: 'Sora Takahashi',
      email: 'sora.t@traveler.org',
      role: 'Traveler',
      trips: '1 trip',
      payments: 'PayPal',
      cascade: '1 travel and 1 payment method in PostgreSQL & Neo4j',
    },
  ];

  readonly travels: readonly TravelRow[] = [
    {
      route: 'Paris (CDG) → Zurich (ZRH)',
      traveler: 'Traveler: Elena Rostova',
      dates: 'Mar 24 – Mar 28, 2026',
      duration: '4 days',
      activities: 'Old Town Walk, Lake Cruise',
      stay: 'Limmat Village Guesthouse',
      transport: 'Swiss Air LX633 • Rail Pass',
      cascade: '2 activities, 1 stay, and flight edges in PostgreSQL & Neo4j',
    },
    {
      route: 'Zurich (ZRH) → Milan (MXP)',
      traveler: 'Traveler: Marcus Vance',
      dates: 'Apr 12 – Apr 15, 2026',
      duration: '3 days',
      activities: 'Duomo Tour, Brera Gallery',
      stay: 'Brera Boutique Suites',
      transport: 'EuroCity Express Train',
      cascade: '2 activities, 1 stay, and rail edges in PostgreSQL & Neo4j',
    },
  ];

  constructor() {
    if (this.paymentUserId().trim()) {
      this.loadPayments();
    }
  }

  selectTab(tab: EntityTab): void {
    this.activeTab.set(tab);
    const id = this.paymentUserId().trim();
    if (
      tab === 'payments' &&
      id &&
      this.loadedPaymentUserId !== id &&
      !this.loadingPayments() &&
      !this.paymentError()
    ) {
      this.loadPayments(id);
    }
  }

  setPaymentUserId(event: Event): void {
    this.paymentUserId.set((event.target as HTMLInputElement).value);
  }

  loadPayments(userId?: string): void {
    const requestedUserId = (userId ?? this.paymentUserId()).trim();
    if (!requestedUserId) {
      this.paymentError.set('Enter a user ID to load payment methods.');
      return;
    }
    this.paymentUserId.set(requestedUserId);
    this.loadingPayments.set(true);
    this.paymentError.set(null);
    this.paymentMethodService
      .listByUser(requestedUserId)
      .pipe(finalize(() => this.loadingPayments.set(false)))
      .subscribe({
        next: (methods) => {
          this.paymentMethods.set(methods);
          this.loadedPaymentUserId = requestedUserId;
        },
        error: (error: unknown) => {
          this.paymentMethods.set([]);
          this.loadedPaymentUserId = null;
          this.paymentError.set(getApiErrorMessage(error, 'Could not load payment methods.'));
        },
      });
  }

  openCreatePaymentModal(): void {
    this.editingPayment.set(null);
    this.paymentFormError.set(null);
    this.paymentForm.reset({
      userId: this.paymentUserId(),
      provider: 'STRIPE',
      providerMethodId: '',
      label: '',
      default: false,
    });
    this.setPaymentIdentityDisabled(false);
    this.paymentDialogOpen.set(true);
  }

  openEditPayment(method: PaymentMethod): void {
    this.editingPayment.set(method);
    this.paymentFormError.set(null);
    this.paymentForm.reset({
      userId: method.userId,
      provider: method.provider,
      providerMethodId: method.providerMethodId,
      label: method.label ?? '',
      default: method.default,
    });
    this.setPaymentIdentityDisabled(true);
    this.paymentDialogOpen.set(true);
  }

  closePaymentDialog(): void {
    if (this.savingPayment()) {
      return;
    }
    this.paymentDialogOpen.set(false);
    this.editingPayment.set(null);
    this.paymentFormError.set(null);
  }

  savePayment(): void {
    this.paymentForm.markAllAsTouched();
    if (this.paymentForm.invalid) {
      this.paymentFormError.set('Please enter a valid user ID and payment token.');
      return;
    }
    const value = this.paymentForm.getRawValue();
    const editing = this.editingPayment();
    const label = value.label.trim();
    this.savingPayment.set(true);
    this.paymentFormError.set(null);
    const request$ = editing
      ? this.paymentMethodService.update(editing.id, {
          label: label || null,
          default: value.default,
        })
      : this.paymentMethodService.create({
          userId: value.userId.trim(),
          provider: value.provider,
          providerMethodId: value.providerMethodId.trim(),
          label: label || null,
          default: value.default,
        });

    request$.pipe(finalize(() => this.savingPayment.set(false))).subscribe({
      next: (saved) => {
        this.paymentDialogOpen.set(false);
        this.editingPayment.set(null);
        this.paymentUserId.set(saved.userId);
        this.loadedPaymentUserId = null;
        this.loadPayments(saved.userId);
      },
      error: (error: unknown) =>
        this.paymentFormError.set(
          getApiErrorMessage(
            error,
            editing ? 'Could not update the payment method.' : 'Could not create the payment method.',
          ),
        ),
    });
  }

  setDefaultPayment(method: PaymentMethod): void {
    if (method.default || this.settingDefaultId()) {
      return;
    }
    this.settingDefaultId.set(method.id);
    this.paymentError.set(null);
    this.paymentMethodService
      .update(method.id, { default: true })
      .pipe(finalize(() => this.settingDefaultId.set(null)))
      .subscribe({
        next: () => this.loadPayments(method.userId),
        error: (error: unknown) =>
          this.paymentError.set(
            getApiErrorMessage(error, 'Could not set the default payment method.'),
          ),
      });
  }

  openDeletePayment(method: PaymentMethod): void {
    this.deletePaymentError.set(null);
    this.pendingDeletePayment.set(method);
  }

  closeDeletePayment(): void {
    if (this.deletingPayment()) {
      return;
    }
    this.pendingDeletePayment.set(null);
    this.deletePaymentError.set(null);
  }

  confirmDeletePayment(): void {
    const method = this.pendingDeletePayment();
    if (!method || this.deletingPayment()) {
      return;
    }
    this.deletingPayment.set(true);
    this.deletePaymentError.set(null);
    this.paymentMethodService
      .delete(method.id)
      .pipe(finalize(() => this.deletingPayment.set(false)))
      .subscribe({
        next: () => {
          this.pendingDeletePayment.set(null);
          this.paymentMethods.update((methods) => methods.filter((item) => item.id !== method.id));
        },
        error: (error: unknown) =>
          this.deletePaymentError.set(
            getApiErrorMessage(error, 'Could not delete the payment method.'),
          ),
      });
  }

  providerIcon(provider: PaymentProvider): string {
    return provider === 'STRIPE' ? 'credit_card' : 'account_balance_wallet';
  }

  formatDate(value: string): string {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? '—' : date.toLocaleDateString();
  }

  openCreateModal(): void {
    if (this.activeTab() === 'payments') {
      this.openCreatePaymentModal();
      return;
    }
    this.modal.set({
      title: this.activeTabConfig().actionLabel,
      body: 'Create a new record with automatic validation and PostgreSQL + Neo4j synchronization.',
      destructive: false,
    });
  }

  openEdit(entity: string, name: string): void {
    this.modal.set({
      title: `Edit ${entity}: ${name}`,
      body: 'Updates propagate to related PostgreSQL tables and Neo4j graph relationships.',
      destructive: false,
    });
  }

  openDelete(entity: string, name: string, cascade: string): void {
    this.modal.set({
      title: `Delete ${entity}: ${name}`,
      body: `Cascading delete will also remove ${cascade}.`,
      destructive: true,
    });
  }

  closeModal(): void {
    this.modal.set(null);
  }

  private setPaymentIdentityDisabled(disabled: boolean): void {
    const controls = [
      this.paymentForm.controls.userId,
      this.paymentForm.controls.provider,
      this.paymentForm.controls.providerMethodId,
    ];
    for (const control of controls) {
      if (disabled) {
        control.disable();
      } else {
        control.enable();
      }
    }
  }
}
