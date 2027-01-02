import { DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { ToastService } from '../../core/services/notifications/toast.service';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';
import { AuthService } from '../../core/services/auth/auth.service';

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
  id: string;
  firstName: string;
  lastName: string;
  name: string;
  email: string;
  role: 'ADMIN' | 'MANAGER' | 'TRAVELER' | null;
  gender: 'FEMALE' | 'MALE';
  address: string;
  phone: string;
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

interface Gateway {
  name: string;
  key: string;
  icon: string;
  tone: 'primary' | 'secondary';
  description: string;
  docsLabel: string;
  docsUrl: string;
  cascade: string;
}

interface ModalState {
  title: string;
  body: string;
  destructive: boolean;
}

@Component({
  selector: 'app-admin-dashboard',
  imports: [AppShellComponent, PageHeaderComponent, ReactiveFormsModule, DecimalPipe],
  templateUrl: './admin-dashboard.html',
  styleUrl: './admin-dashboard.scss',
})
export class AdminDashboardComponent {
  private readonly http = inject(HttpClient);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly toast = inject(ToastService);
  private readonly auth = inject(AuthService);
  readonly loadingUsers = signal(false);
  readonly savingUser = signal(false);
  readonly deletingUser = signal(false);
  readonly userDialog = signal(false);
  readonly editingUser = signal<UserRow | null>(null);
  readonly pendingDelete = signal<UserRow | null>(null);
  readonly users = signal<readonly UserRow[]>([]);
  readonly roleStats = computed(() => {
    const users = this.users();
    const admins = users.filter((user) => user.role === 'ADMIN').length;
    const managers = users.filter((user) => user.role === 'MANAGER').length;
    const travelers = users.filter((user) => user.role === 'TRAVELER').length;
    return { total: users.length, admins, managers, travelers };
  });
  readonly userForm = this.fb.group({
    username: ['', [Validators.required, Validators.minLength(3)]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    role: ['TRAVELER' as 'ADMIN' | 'MANAGER' | 'TRAVELER', Validators.required],
    gender: ['FEMALE' as 'FEMALE' | 'MALE', Validators.required],
    address: ['', Validators.required],
    phone: ['', Validators.required],
  });
  readonly tabs: readonly EntityTabConfig[] = [
    { key: 'users', label: 'Users', icon: 'group', actionLabel: 'Add user' },
    { key: 'travels', label: 'Travels', icon: 'flight_takeoff', actionLabel: 'Add travel' },
    {
      key: 'payments',
      label: 'Payment',
      icon: 'credit_card',
      actionLabel: 'Add payment method',
    },
  ];

  readonly activeTab = signal<EntityTab>('users');
  readonly activeTabConfig = computed<EntityTabConfig>(
    () => this.tabs.find((tab) => tab.key === this.activeTab()) ?? this.tabs[0]!
  );
  readonly modal = signal<ModalState | null>(null);

  readonly metrics: readonly Metric[] = [
    {
      label: 'Users',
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
      label: 'Payment',
      value: '2 Active',
      subtitle: 'Stripe & PayPal Sandbox',
      tone: 'primary',
    },
    {
      label: 'Cascading Integrity',
      value: '100%',
      subtitle: '0 orphaned graph nodes',
      tone: 'muted',
    },
  ];

  constructor() {
    this.loadUsers();
  }

  isCurrentUser(user: UserRow | null): boolean {
    return !!user && this.auth.currentUser()?.id === user.id;
  }

  loadUsers(): void {
    this.loadingUsers.set(true);
    this.http
      .get<UserRow[]>('/api/users')
      .pipe(finalize(() => this.loadingUsers.set(false)))
      .subscribe({
        next: (users) => this.users.set(users),
        error: (error: unknown) =>
          this.toast.showError(this.backendErrorMessage(error, 'Could not load users.')),
      });
  }

  openCreateModal(): void {
    if (this.activeTab() !== 'users') {
      this.modal.set({
        title: this.activeTabConfig().actionLabel,
        body: 'This record type is not available here yet.',
        destructive: false,
      });
      return;
    }
    this.editingUser.set(null);
    this.userForm.reset({
      username: '',
      password: '',
      firstName: '',
      lastName: '',
      email: '',
      role: 'TRAVELER',
      gender: 'FEMALE',
      address: '',
      phone: '',
    });
    this.userForm.controls.username.enable();
    this.userForm.controls.password.enable();
    this.userForm.controls.username.setValidators([Validators.required, Validators.minLength(3)]);
    this.userForm.controls.password.setValidators([Validators.required, Validators.minLength(8)]);
    this.userForm.controls.username.updateValueAndValidity();
    this.userForm.controls.password.updateValueAndValidity();
    this.userDialog.set(true);
  }

  openEditUser(user: UserRow): void {
    if (this.isCurrentUser(user)) return;
    this.editingUser.set(user);
    this.userForm.reset({
      username: '',
      password: '',
      firstName: user.firstName,
      lastName: user.lastName,
      email: user.email,
      role: user.role ?? 'TRAVELER',
      gender: user.gender,
      address: user.address,
      phone: user.phone,
    });
    this.userForm.controls.username.clearValidators();
    this.userForm.controls.password.clearValidators();
    this.userForm.controls.username.setValue('');
    this.userForm.controls.password.setValue('');
    this.userForm.controls.username.updateValueAndValidity();
    this.userForm.controls.password.updateValueAndValidity();
    this.userForm.controls.username.disable();
    this.userForm.controls.password.disable();
    this.userDialog.set(true);
  }

  saveUser(): void {
    this.userForm.markAllAsTouched();
    if (this.userForm.invalid) return;
    this.savingUser.set(true);
    const value = this.userForm.getRawValue();
    const user = this.editingUser();
    const request = user
      ? this.http.put<UserRow>(`/api/users/${user.id}`, {
          firstName: value.firstName,
          lastName: value.lastName,
          name: user.name,
          email: user.email,
          role: value.role,
          gender: value.gender,
          address: value.address,
          phone: value.phone,
        })
      : this.http.post<UserRow>('/api/users', {
          ...value,
          name: value.username,
        });
    request.pipe(finalize(() => this.savingUser.set(false))).subscribe({
      next: () => {
        this.userDialog.set(false);
        this.toast.showSuccess(user ? 'User updated.' : 'User created.');
        this.loadUsers();
      },
      error: (error: unknown) =>
        this.toast.showError(
          this.backendErrorMessage(
            error,
            user
              ? 'Could not update the user. Check the details and try again.'
              : 'Could not create the user. Check the details and try again.'
          )
        ),
    });
  }

  confirmDeleteUser(): void {
    const user = this.pendingDelete();
    if (!user || this.isCurrentUser(user)) return;
    this.deletingUser.set(true);
    this.http
      .delete(`/api/users/${user.id}`)
      .pipe(finalize(() => this.deletingUser.set(false)))
      .subscribe({
        next: () => {
          this.pendingDelete.set(null);
          this.toast.showSuccess('User deleted.');
          this.loadUsers();
        },
        error: (error: unknown) =>
          this.toast.showError(this.backendErrorMessage(error, 'Could not delete the user.')),
      });
  }

  private backendErrorMessage(error: unknown, fallback: string): string {
    if (!(error instanceof HttpErrorResponse)) return fallback;
    const payload: unknown = error.error;
    if (typeof payload === 'string' && payload.trim()) return payload;
    if (typeof payload !== 'object' || payload === null) return fallback;
    for (const key of ['message', 'detail', 'title']) {
      const value = (payload as Record<string, unknown>)[key];
      if (typeof value === 'string' && value.trim()) return value;
    }
    return fallback;
  }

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

  readonly gateways: readonly Gateway[] = [
    {
      name: 'Stripe Sandbox',
      key: 'pk_test_51N...triprise',
      icon: 'credit_card',
      tone: 'primary',
      description: 'Processes card payments and cascading refund webhooks for travel bookings.',
      docsLabel: 'Stripe Docs',
      docsUrl: 'https://stripe.com/docs/development',
      cascade: 'linked traveler card tokens in PostgreSQL',
    },
    {
      name: 'PayPal Sandbox',
      key: 'sb-triprise@business.example',
      icon: 'account_balance_wallet',
      tone: 'secondary',
      description: 'Supports Express Checkout and OAuth2 sandbox wallet disbursements.',
      docsLabel: 'PayPal Docs',
      docsUrl: 'https://developer.paypal.com/home',
      cascade: 'linked PayPal billing agreements in PostgreSQL',
    },
  ];

  selectTab(tab: EntityTab): void {
    this.activeTab.set(tab);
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
}
