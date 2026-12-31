import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { AuthService } from '../services/auth/auth.service';
import { guestGuard } from './guest.guard';

describe('guestGuard', () => {
  it('allows unauthenticated guests', () => {
    const auth = { isAuthenticated: () => false };
    TestBed.configureTestingModule({ providers: [{ provide: AuthService, useValue: auth }] });

    const result = TestBed.runInInjectionContext(() =>
      guestGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );

    expect(result).toBe(true);
  });

  it('redirects authenticated users to the dashboard', () => {
    const dashboardUrlTree = {};
    const router = {
      createUrlTree: vi.fn(() => dashboardUrlTree),
    };
    const auth = { isAuthenticated: () => true };
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: auth },
        { provide: Router, useValue: router },
      ],
    });

    const result = TestBed.runInInjectionContext(() =>
      guestGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );

    expect(router.createUrlTree).toHaveBeenCalledWith(['/dashboard']);
    expect(result).toBe(dashboardUrlTree);
  });
});
