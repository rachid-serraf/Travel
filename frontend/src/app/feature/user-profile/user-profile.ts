import { Component, inject, signal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';
import { AuthService, type Gender } from '../../core/services/auth/auth.service';

@Component({
  selector: 'app-user-profile',
  imports: [AppShellComponent],
  templateUrl: './user-profile.html',
  styleUrl: './user-profile.scss',
})
export class UserProfileComponent {
  private readonly auth = inject(AuthService);
  readonly saveLabel = signal('Save changes');

  get avatarSource(): string {
    switch (this.auth.currentUser()?.gender) {
      case 'MALE':
        return 'images/avatar_men.png';
      case 'FEMALE':
      default:
        return 'images/avatar_women.jpg';
    }
  }

  get gender(): Gender | undefined {
    return this.auth.currentUser()?.gender;
  }

  get email(): string {
    return this.auth.currentUser()?.email ?? '';
  }

  saveProfile(): void {
    this.saveLabel.set('Saved');
    setTimeout(() => this.saveLabel.set('Save changes'), 1500);
  }
}
