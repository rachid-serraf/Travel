import { Component, signal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';

@Component({
  selector: 'app-user-profile',
  imports: [AppShellComponent],
  templateUrl: './user-profile.html',
  styleUrl: './user-profile.scss',
})
export class UserProfileComponent {
  readonly saveLabel = signal('Save changes');

  saveProfile(): void {
    this.saveLabel.set('Saved');
    setTimeout(() => this.saveLabel.set('Save changes'), 1500);
  }
}
