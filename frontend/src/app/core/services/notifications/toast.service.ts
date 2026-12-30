import { Injectable, signal } from '@angular/core';

export interface ToastMessage {
  id: number;
  kind: 'error';
  message: string;
}

@Injectable({ providedIn: 'root' })
export class ToastService {
  private sequence = 0;
  private dismissTimer?: ReturnType<typeof setTimeout>;
  readonly current = signal<ToastMessage | null>(null);

  showError(message: string): void {
    this.current.set({ id: ++this.sequence, kind: 'error', message });
    clearTimeout(this.dismissTimer);
    this.dismissTimer = setTimeout(() => this.dismiss(), 6500);
  }

  dismiss(): void {
    clearTimeout(this.dismissTimer);
    this.current.set(null);
  }
}
