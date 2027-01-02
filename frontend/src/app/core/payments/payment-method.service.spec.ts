import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { getApiErrorMessage } from './payment-method-error';
import { PaymentMethodService } from './payment-method.service';

describe('PaymentMethodService', () => {
  let service: PaymentMethodService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(PaymentMethodService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('lists methods by user id and normalizes the default flag', () => {
    let result: unknown;

    service.listByUser('user-1').subscribe((methods) => (result = methods));

    const request = controller.expectOne(
      (req) => req.url === '/api/payments/methods' && req.params.get('userId') === 'user-1',
    );
    expect(request.request.method).toBe('GET');
    request.flush([
      {
        id: 'm-1',
        userId: 'user-1',
        provider: 'STRIPE',
        providerMethodId: 'pm_123',
        label: 'Travel card',
        isDefault: true,
        createdAt: '2026-01-01T10:00:00Z',
        updatedAt: '2026-01-01T10:00:00Z',
      },
    ]);

    expect(result).toEqual([
      {
        id: 'm-1',
        userId: 'user-1',
        provider: 'STRIPE',
        providerMethodId: 'pm_123',
        label: 'Travel card',
        default: true,
        createdAt: '2026-01-01T10:00:00Z',
        updatedAt: '2026-01-01T10:00:00Z',
      },
    ]);
  });

  it('creates, updates, and deletes payment methods', () => {
    service
      .create({
        userId: 'user-1',
        provider: 'PAYPAL',
        providerMethodId: 'ba_1',
        label: 'Wallet',
        default: true,
      })
      .subscribe();
    const create = controller.expectOne('/api/payments/methods');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual({
      userId: 'user-1',
      provider: 'PAYPAL',
      providerMethodId: 'ba_1',
      label: 'Wallet',
      default: true,
    });
    create.flush({
      id: 'm-2',
      userId: 'user-1',
      provider: 'PAYPAL',
      providerMethodId: 'ba_1',
      label: 'Wallet',
      default: true,
      createdAt: '2026-01-01T10:00:00Z',
      updatedAt: '2026-01-01T10:00:00Z',
    });

    service.update('m-2', { label: 'Updated', default: false }).subscribe();
    const update = controller.expectOne('/api/payments/methods/m-2');
    expect(update.request.method).toBe('PATCH');
    expect(update.request.body).toEqual({ label: 'Updated', default: false });
    update.flush({
      id: 'm-2',
      userId: 'user-1',
      provider: 'PAYPAL',
      providerMethodId: 'ba_1',
      label: 'Updated',
      default: false,
      createdAt: '2026-01-01T10:00:00Z',
      updatedAt: '2026-01-01T10:00:00Z',
    });

    service.delete('m-2').subscribe();
    const remove = controller.expectOne('/api/payments/methods/m-2');
    expect(remove.request.method).toBe('DELETE');
    remove.flush(null);
  });

  it('maps backend errors to readable messages', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: { message: 'Request validation failed', fields: { userId: 'Invalid UUID' } },
    });

    expect(getApiErrorMessage(error, 'fallback')).toBe(
      'Request validation failed: userId: Invalid UUID',
    );
  });
});
