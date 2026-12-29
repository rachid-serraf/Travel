import { Component, signal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';

type DayKey = 'all' | 'day-1' | 'day-2' | 'day-3' | 'day-4';

interface DayTab {
  key: DayKey;
  label: string;
}

interface ScheduleItem {
  time: string;
  title: string;
  detail: string;
  tag: string;
}

interface DayCard {
  key: Exclude<DayKey, 'all'>;
  title: string;
  subtitle: string;
  items: readonly ScheduleItem[];
}

@Component({
  selector: 'app-travel-itinerary',
  imports: [AppShellComponent],
  templateUrl: './travel-itinerary.html',
  styleUrl: './travel-itinerary.scss',
})
export class TravelItineraryComponent {
  readonly activeDay = signal<DayKey>('all');

  readonly dayTabs: readonly DayTab[] = [
    { key: 'all', label: 'All Days' },
    { key: 'day-1', label: 'Day 1 • Mar 24' },
    { key: 'day-2', label: 'Day 2 • Mar 25' },
    { key: 'day-3', label: 'Day 3 • Mar 26' },
    { key: 'day-4', label: 'Day 4 • Mar 27' },
  ];

  readonly days: readonly DayCard[] = [
    {
      key: 'day-1',
      title: 'DAY 1 — MAR 24, 2026',
      subtitle: 'Arrival & Check-in',
      items: [
        {
          time: '10:00 AM',
          title: 'Arrive at Zurich Airport (ZRH)',
          detail: 'Swiss Air LX633 • Terminal 1',
          tag: 'Flight',
        },
        {
          time: '04:30 PM',
          title: 'Check-in at Limmat Village Guesthouse',
          detail: 'Limmatquai 42, Zurich',
          tag: 'Stay',
        },
      ],
    },
    {
      key: 'day-2',
      title: 'DAY 2 — MAR 25, 2026',
      subtitle: 'Guided Activities',
      items: [
        {
          time: '09:30 AM',
          title: 'Zurich Old Town Walking Tour',
          detail: 'Niederdorf & Grossmünster • 2.5 hours',
          tag: 'Activity',
        },
      ],
    },
    {
      key: 'day-3',
      title: 'DAY 3 — MAR 26, 2026',
      subtitle: 'Lake & Rail',
      items: [
        {
          time: '01:30 PM',
          title: 'Lake Zurich Panoramic Cruise',
          detail: 'Bürkliplatz Pier • Covered by Swiss Travel Pass',
          tag: 'Activity',
        },
      ],
    },
    {
      key: 'day-4',
      title: 'DAY 4 — MAR 27, 2026',
      subtitle: 'Free Day',
      items: [
        {
          time: '11:00 AM',
          title: 'Kunsthaus Zurich & Bahnhofstrasse',
          detail: 'Self-guided museum visit',
          tag: 'Leisure',
        },
      ],
    },
  ];

  selectDay(day: DayKey): void {
    this.activeDay.set(day);
  }
}
