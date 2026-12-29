import { Component, input } from '@angular/core';
import { TopNavComponent, type NavKey } from '../top-nav/top-nav';

@Component({
  selector: 'app-shell',
  imports: [TopNavComponent],
  templateUrl: './app-shell.html',
  styleUrl: './app-shell.scss',
})
export class AppShellComponent {
  readonly activeNav = input<NavKey | null>(null);
  readonly searchLabel = input('Search');
  readonly profileActive = input(false);
  readonly frameGap = input<'lg' | 'xl'>('lg');
}
