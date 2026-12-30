import { Component, inject, input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth/auth.service';
import { BrandLogoComponent } from '../brand-logo/brand-logo';

export type NavKey = 'dashboard' | 'planner' | 'itinerary' | 'bookings' | 'settings';

interface NavItem {
  key: NavKey;
  label: string;
  route: string;
}

@Component({
  selector: 'app-top-nav',
  imports: [RouterLink, BrandLogoComponent],
  templateUrl: './top-nav.html',
  styleUrl: './top-nav.scss',
})
export class TopNavComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly activeNav = input<NavKey | null>(null);
  readonly searchLabel = input('Search');
  readonly profileActive = input(false);

  readonly navItems: readonly NavItem[] = [
    { key: 'dashboard', label: 'Dashboard', route: '/dashboard' },
    { key: 'planner', label: 'Planner', route: '/planner' },
    { key: 'itinerary', label: 'Itinerary', route: '/itinerary' },
    { key: 'bookings', label: 'Bookings', route: '/bookings' },
    { key: 'settings', label: 'Settings', route: '/settings' },
  ];

  get avatarSource(): string {
    switch (this.auth.currentUser()?.gender) {
      case 'MALE':
        return 'images/avatar_men.png';
      case 'FEMALE':
      default:
        return 'images/avatar_women.jpg';
    }
  }

  logout(): void {
    this.auth.logout().subscribe(() => void this.router.navigateByUrl('/login'));
  }
}
