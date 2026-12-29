import { Routes } from '@angular/router';
import { adminGuard } from './core/auth/auth.guard';
import { AdminAuthComponent } from './feature/admin-auth/admin-auth';
import { AdminDashboardComponent } from './feature/admin-dashboard/admin-dashboard';
import { SettingsComponent } from './feature/settings/settings';
import { TravelBookingsComponent } from './feature/travel-bookings/travel-bookings';
import { TravelItineraryComponent } from './feature/travel-itinerary/travel-itinerary';
import { TravelPlannerComponent } from './feature/travel-planner/travel-planner';
import { UserProfileComponent } from './feature/user-profile/user-profile';

export const routes: Routes = [
  { path: 'login', component: AdminAuthComponent },
  { path: 'dashboard', component: AdminDashboardComponent }, //, canActivate: [adminGuard] },
  { path: 'planner', component: TravelPlannerComponent },
  { path: 'itinerary', component: TravelItineraryComponent },
  { path: 'bookings', component: TravelBookingsComponent },
  { path: 'profile', component: UserProfileComponent },
  { path: 'settings', component: SettingsComponent },
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: '**', redirectTo: 'dashboard' },
];
