import { Injectable, signal } from '@angular/core';

export interface ToastMessage {
  id: number;
  kind: 'error' | 'info' | 'success';
  message: string;
}

@Injectable({ providedIn: 'root' })
export class ToastService {
  private sequence = 0;
  private dismissTimer?: ReturnType<typeof setTimeout>;
  readonly current = signal<ToastMessage | null>(null);

  showError(message: string): void {
    this.show('error', message);
  }

  showInfo(message: string): void {
    this.show('info', message);
  }

  showSuccess(message: string): void {
    this.show('success', message);
  }

  private show(kind: ToastMessage['kind'], message: string): void {
    this.current.set({ id: ++this.sequence, kind, message });
    clearTimeout(this.dismissTimer);
    this.dismissTimer = setTimeout(() => this.dismiss(), 6500);
  }

  dismiss(): void {
    clearTimeout(this.dismissTimer);
    this.current.set(null);
  }
}
