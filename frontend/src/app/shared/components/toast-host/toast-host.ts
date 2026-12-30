import { Component, inject } from '@angular/core';
import { ToastService } from '../../../core/services/notifications/toast.service';

@Component({
  selector: 'app-toast-host',
  templateUrl: './toast-host.html',
  styleUrl: './toast-host.scss',
})
export class ToastHostComponent {
  readonly toast = inject(ToastService);
}
