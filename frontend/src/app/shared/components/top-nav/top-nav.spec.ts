import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../../core/services/auth/auth.service';
import { TopNavComponent } from './top-nav';

describe('TopNavComponent', () => {
  let fixture: ComponentFixture<TopNavComponent>;
  let auth: { currentUser: ReturnType<typeof signal>; logout: ReturnType<typeof vi.fn> };

  beforeEach(async () => {
    auth = {
      currentUser: signal({
        id: 'user-1',
        username: 'alex',
        role: 'ADMIN',
        gender: 'MALE',
        email: null,
        expiresAt: Date.now() + 60_000,
      }),
      logout: vi.fn(() => of(void 0)),
    };

    await TestBed.configureTestingModule({
      imports: [TopNavComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: auth },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TopNavComponent);
  });

  it('chooses the avatar for the current user gender', () => {
    expect(fixture.componentInstance.avatarSource).toBe('images/avatar_men.png');

    auth.currentUser.set({
      id: 'user-1',
      username: 'alex',
      role: 'ADMIN',
      gender: 'FEMALE',
      email: null,
      expiresAt: Date.now() + 60_000,
    });

    expect(fixture.componentInstance.avatarSource).toBe('images/avatar_women.jpg');
  });

  it('logs out and navigates to login', () => {
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);

    fixture.componentInstance.logout();

    expect(auth.logout).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/login');
  });
});
