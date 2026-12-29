import { Component, signal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

@Component({
  selector: 'app-settings',
  imports: [AppShellComponent, PageHeaderComponent],
  templateUrl: './settings.html',
  styleUrl: './settings.scss',
})
export class SettingsComponent {
  readonly saveLabel = signal('Save settings');

  saveSettings(): void {
    this.saveLabel.set('Saved');
    setTimeout(() => this.saveLabel.set('Save settings'), 1500);
  }
}
