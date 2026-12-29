import { Component, signal } from '@angular/core';
import { BrandLogoComponent } from '../../shared/components/brand-logo/brand-logo';

type AuthTab = 'signin' | 'register';

@Component({
  selector: 'app-admin-auth',
  imports: [BrandLogoComponent],
  templateUrl: './admin-auth.html',
  styleUrl: './admin-auth.scss',
})
export class AdminAuthComponent {
  readonly activeTab = signal<AuthTab>('signin');
  readonly showSigninPassword = signal(false);
  readonly showRegisterPassword = signal(false);

  selectTab(tab: AuthTab): void {
    this.activeTab.set(tab);
  }

  toggleSigninPassword(): void {
    this.showSigninPassword.update((visible) => !visible);
  }

  toggleRegisterPassword(): void {
    this.showRegisterPassword.update((visible) => !visible);
  }
}
