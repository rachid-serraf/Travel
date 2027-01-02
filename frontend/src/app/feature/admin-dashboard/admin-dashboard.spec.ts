import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AdminDashboardComponent } from './admin-dashboard';

describe('AdminDashboardComponent payment methods', () => {
  let controller: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminDashboardComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('loads and renders payment methods for a user', () => {
    const fixture = TestBed.createComponent(AdminDashboardComponent);
    const component = fixture.componentInstance;
    const userId = '11111111-1111-1111-1111-111111111111';

    component.loadPayments(userId);
    controller.expectOne((req) => req.params.get('userId') === userId).flush([
      {
        id: 'm-1',
        userId,
        provider: 'STRIPE',
        providerMethodId: 'pm_123',
        label: 'Travel card',
        default: true,
        createdAt: '2026-01-01T10:00:00Z',
        updatedAt: '2026-01-01T10:00:00Z',
      },
    ]);
    component.selectTab('payments');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Travel card');
    expect(fixture.nativeElement.textContent).toContain('pm_123');
  });

  it('shows a readable error when loading fails', () => {
    const fixture = TestBed.createComponent(AdminDashboardComponent);
    const component = fixture.componentInstance;
    const userId = '22222222-2222-2222-2222-222222222222';

    component.loadPayments(userId);
    controller
      .expectOne((req) => req.params.get('userId') === userId)
      .flush({}, { status: 403, statusText: 'Forbidden' });
    component.selectTab('payments');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Admin access is required');
    expect(component.paymentMethods()).toEqual([]);
  });

  it('validates the user id before loading', () => {
    const fixture = TestBed.createComponent(AdminDashboardComponent);
    const component = fixture.componentInstance;

    component.setPaymentUserId({ target: { value: '   ' } } as unknown as Event);
    component.loadPayments();

    expect(component.paymentError()).toContain('Enter a user ID');
    controller.expectNone('/api/payments/methods');
  });

  it('keeps the create dialog open and shows the API error when saving fails', () => {
    const fixture = TestBed.createComponent(AdminDashboardComponent);
    const component = fixture.componentInstance;
    component.openCreatePaymentModal();
    component.paymentForm.patchValue({
      userId: '33333333-3333-3333-3333-333333333333',
      provider: 'PAYPAL',
      providerMethodId: 'ba_1',
      label: 'Wallet',
    });

    component.savePayment();
    controller
      .expectOne('/api/payments/methods')
      .flush(
        { message: 'Provider token is invalid' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(component.paymentDialogOpen()).toBe(true);
    expect(component.paymentFormError()).toContain('Provider token is invalid');
  });
});
