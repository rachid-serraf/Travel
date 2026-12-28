import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-dashboard',
  template: `
    <main class="dashboard">
      <header class="topbar">
        <div>
          <p class="eyebrow">Travel Admin</p>
          <h1>Dashboard</h1>
        </div>
        <button type="button" class="logout" (click)="logout()">Sign out</button>
      </header>

      <section class="panel">
        <h2>Welcome, {{ auth.currentUser()?.username }}</h2>
        <p>Role: <strong>{{ auth.currentUser()?.role }}</strong></p>
        <p>Your session is kept in memory and signed with a short-lived token.</p>
      </section>
    </main>
  `,
  styles: [
    `
      .dashboard {
        min-height: 100vh;
        padding: 2rem;
        background: #f8fafc;
        color: #0f172a;
      }
      .topbar {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 1rem;
        max-width: 960px;
        margin: 0 auto 1.5rem;
      }
      .eyebrow {
        margin: 0 0 0.25rem;
        font-size: 0.75rem;
        font-weight: 700;
        letter-spacing: 0.12em;
        text-transform: uppercase;
        color: #2563eb;
      }
      h1,
      h2 {
        margin: 0;
      }
      .panel {
        max-width: 960px;
        margin: 0 auto;
        padding: 2rem;
        border-radius: 1rem;
        background: #fff;
        box-shadow: 0 10px 30px rgba(15, 23, 42, 0.08);
      }
      .panel p {
        color: #475569;
      }
      .logout {
        padding: 0.6rem 1rem;
        border: 1px solid #cbd5e1;
        border-radius: 0.55rem;
        background: #fff;
        color: #0f172a;
        font: inherit;
        cursor: pointer;
      }
      @media (max-width: 600px) {
        .dashboard {
          padding: 1rem;
        }
        .topbar {
          align-items: flex-start;
        }
      }
    `,
  ],
})
export class DashboardComponent {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  logout(): void {
    this.auth.logout().subscribe(() => {
      void this.router.navigate(['/login']);
    });
  }
}
