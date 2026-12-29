import { Component, signal, type WritableSignal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header';

interface Activity {
  title: string;
  schedule: string;
}

interface PlannerTemplate {
  name: string;
  summary: string;
  destinations: string;
  duration: string;
  stay: string;
  transport: string;
}

@Component({
  selector: 'app-travel-planner',
  imports: [AppShellComponent, PageHeaderComponent],
  templateUrl: './travel-planner.html',
  styleUrl: './travel-planner.scss',
})
export class TravelPlannerComponent {
  readonly assignedTraveler = signal('Elena Rostova');
  readonly duration = signal('4 days');
  readonly destinations = signal('Paris (CDG) → Zurich (ZRH)');
  readonly startDate = signal('2026-03-24');
  readonly endDate = signal('2026-03-28');
  readonly stay = signal('Limmat Village Guesthouse');
  readonly transport = signal('Swiss Air LX633 + Rail Pass');
  readonly createLabel = signal('Create travel');

  readonly activities = signal<readonly Activity[]>([
    { title: 'Zurich Old Town Walking Tour', schedule: 'Day 2 • 09:30 AM' },
    { title: 'Lake Zurich Panoramic Cruise', schedule: 'Day 3 • 01:30 PM' },
  ]);

  readonly templates: readonly PlannerTemplate[] = [
    {
      name: 'Alpine Rail Loop',
      summary: 'Zurich → Lucerne • 5 days',
      destinations: 'Zurich (ZRH) → Lucerne → Interlaken',
      duration: '5 days',
      stay: 'Alpine Lodge Lucerne',
      transport: 'Swiss Travel Pass',
    },
    {
      name: 'Milan Design Weekend',
      summary: 'Zurich → Milan • 3 days',
      destinations: 'Zurich (ZRH) → Milan (MXP)',
      duration: '3 days',
      stay: 'Brera Boutique Suites',
      transport: 'EuroCity Express Train',
    },
    {
      name: 'Geneva Summit',
      summary: 'Paris → Geneva • 2 days',
      destinations: 'Paris (CDG) → Geneva (GVA)',
      duration: '2 days',
      stay: "Hotel d'Angleterre",
      transport: 'TGV Lyria High-Speed',
    },
  ];

  setInput(target: WritableSignal<string>, event: Event): void {
    target.set((event.target as HTMLInputElement | HTMLSelectElement).value);
  }

  loadTemplate(template: PlannerTemplate): void {
    this.destinations.set(template.destinations);
    this.duration.set(template.duration);
    this.stay.set(template.stay);
    this.transport.set(template.transport);
  }

  addActivity(): void {
    this.activities.update((activities) => [
      ...activities,
      { title: 'Local Culinary Walk', schedule: 'Day 4 • 12:00 PM' },
    ]);
  }

  removeActivity(index: number): void {
    this.activities.update((activities) => activities.filter((_, i) => i !== index));
  }

  createTravel(): void {
    this.createLabel.set('Created');
    setTimeout(() => this.createLabel.set('Create travel'), 1500);
  }
}
