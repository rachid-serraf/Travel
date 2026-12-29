import { Component, computed, signal } from '@angular/core';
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
  imports: [AppShellComponent, PageHeaderComponent],
  templateUrl: './admin-dashboard.html',
  styleUrl: './admin-dashboard.scss',
})
export class AdminDashboardComponent {
  readonly tabs: readonly EntityTabConfig[] = [
    { key: 'users', label: 'Users & Travelers', icon: 'group', actionLabel: 'Add user' },
    { key: 'travels', label: 'Travels', icon: 'flight_takeoff', actionLabel: 'Add travel' },
    {
      key: 'payments',
      label: 'Payment Gateways',
      icon: 'credit_card',
      actionLabel: 'Add payment method',
    },
  ];

  readonly activeTab = signal<EntityTab>('users');
  readonly activeTabConfig = computed<EntityTabConfig>(
    () => this.tabs.find((tab) => tab.key === this.activeTab()) ?? this.tabs[0]!,
  );
  readonly modal = signal<ModalState | null>(null);

  readonly metrics: readonly Metric[] = [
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
      label: 'Payment Gateways',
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

  openCreateModal(): void {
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
}
