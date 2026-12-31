import { TestBed } from '@angular/core/testing';
import { ToastService } from './toast.service';

describe('ToastService', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({});
  });

  afterEach(() => vi.useRealTimers());

  it('shows and auto-dismisses the current toast', () => {
    const service = TestBed.inject(ToastService);

    service.showSuccess('Saved');

    expect(service.current()).toEqual({ id: 1, kind: 'success', message: 'Saved' });
    vi.advanceTimersByTime(6500);
    expect(service.current()).toBeNull();
  });

  it('replaces a toast and cancels its previous dismissal', () => {
    const service = TestBed.inject(ToastService);
    service.showError('First');
    vi.advanceTimersByTime(3000);

    service.showInfo('Second');
    vi.advanceTimersByTime(3500);

    expect(service.current()).toEqual({ id: 2, kind: 'info', message: 'Second' });
    vi.advanceTimersByTime(3000);
    expect(service.current()).toBeNull();
  });

  it('dismisses explicitly', () => {
    const service = TestBed.inject(ToastService);
    service.showError('Failed');

    service.dismiss();

    expect(service.current()).toBeNull();
  });
});
