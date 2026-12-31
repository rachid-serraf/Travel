import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../core/services/auth/auth.service';
import { ToastService } from '../../core/services/notifications/toast.service';
import { AdminAuthComponent } from './admin-auth';

describe('AdminAuthComponent', () => {
  let fixture: ComponentFixture<AdminAuthComponent>;
  let auth: { login: ReturnType<typeof vi.fn> };
  let router: { navigateByUrl: ReturnType<typeof vi.fn> };
  let toast: { showSuccess: ReturnType<typeof vi.fn>; showError: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    auth = { login: vi.fn(() => of({})) };
    router = { navigateByUrl: vi.fn(() => Promise.resolve(true)) };
    toast = { showSuccess: vi.fn(), showError: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [AdminAuthComponent],
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({}) } },
        },
        { provide: ToastService, useValue: toast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AdminAuthComponent);
  });

  it('toggles password visibility', () => {
    expect(fixture.componentInstance.showPassword()).toBe(false);
    fixture.componentInstance.togglePassword();
    expect(fixture.componentInstance.showPassword()).toBe(true);
  });

  it('does not sign in with an invalid form', () => {
    fixture.componentInstance.signIn();

    expect(auth.login).not.toHaveBeenCalled();
    expect(fixture.componentInstance.form.touched).toBe(true);
  });

  it('shows success and navigates after sign in', () => {
    fixture.componentInstance.form.setValue({ username: 'admin', password: 'secret' });

    fixture.componentInstance.signIn();

    expect(auth.login).toHaveBeenCalledWith({ username: 'admin', password: 'secret' });
    expect(toast.showSuccess).toHaveBeenCalledWith('Signed in successfully. Welcome back.');
    expect(router.navigateByUrl).toHaveBeenCalledWith('/dashboard');
  });

  it('shows a specific error for rejected credentials', () => {
    vi.spyOn(console, 'log').mockImplementation(() => undefined);
    auth.login.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 401, statusText: 'Unauthorized' })),
    );
    fixture.componentInstance.form.setValue({ username: 'admin', password: 'wrong' });

    fixture.componentInstance.signIn();

    expect(toast.showError).toHaveBeenCalledWith('The email or password is incorrect.');
  });
});
