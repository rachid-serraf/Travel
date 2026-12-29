import { Component, computed, signal } from '@angular/core';
import { AppShellComponent } from '../../shared/components/app-shell/app-shell';

type BookingMode = 'ai' | 'manual';
type TripType = 'round' | 'oneway';

interface CategoryTab {
  key: string;
  label: string;
}

interface Flight {
  airline: string;
  icon: string;
  tone: 'error' | 'primary' | 'tertiary';
  departureTime: string;
  from: string;
  duration: string;
  arrivalTime: string;
  to: string;
  price: string;
  summary: string;
}

interface ItineraryItem {
  title: string;
  icon: string;
  detail: string;
}

@Component({
  selector: 'app-travel-bookings',
  imports: [AppShellComponent],
  templateUrl: './travel-bookings.html',
  styleUrl: './travel-bookings.scss',
})
export class TravelBookingsComponent {
  readonly bookingMode = signal<BookingMode>('ai');
  readonly tripType = signal<TripType>('round');
  readonly activeCategory = signal('flights');
  readonly selectedFlightSummary = signal('ZRH Airport • 14:00');

  readonly categories: readonly CategoryTab[] = [
    { key: 'flights', label: 'Flights' },
    { key: 'stays', label: 'Stays' },
    { key: 'transport', label: 'Transport' },
    { key: 'experiences', label: 'Experiences' },
    { key: 'packages', label: 'Packages' },
    { key: 'aitrips', label: 'AI Trips' },
    { key: 'deals', label: 'Deals' },
  ];

  readonly flights: readonly Flight[] = [
    {
      airline: 'Swiss Air',
      icon: 'flight_takeoff',
      tone: 'error',
      departureTime: '08:45 AM',
      from: 'Paris, FR (CDG)',
      duration: '1h 15m',
      arrivalTime: '10:00 AM',
      to: 'Zurich, CH (ZRH)',
      price: '$185.00',
      summary: 'Swiss Air • 08:45 AM – 10:00 AM',
    },
    {
      airline: 'Air France',
      icon: 'airlines',
      tone: 'primary',
      departureTime: '12:30 PM',
      from: 'Paris, FR (CDG)',
      duration: '1h 20m',
      arrivalTime: '01:50 PM',
      to: 'Zurich, CH (ZRH)',
      price: '$210.00',
      summary: 'Air France • 12:30 PM – 01:50 PM',
    },
    {
      airline: 'easyJet',
      icon: 'connecting_airports',
      tone: 'tertiary',
      departureTime: '04:15 PM',
      from: 'Paris, FR (CDG)',
      duration: '1h 25m',
      arrivalTime: '05:40 PM',
      to: 'Zurich, CH (ZRH)',
      price: '$95.00',
      summary: 'easyJet • 04:15 PM – 05:40 PM',
    },
  ];

  readonly itinerary = computed<readonly ItineraryItem[]>(() => [
    {
      title: 'MAR 23 - ARRIVAL IN ZURICH (ZRH)',
      icon: 'flight',
      detail: this.selectedFlightSummary(),
    },
    {
      title: 'MAR 24 - ACCOMMODATION CHECK-IN',
      icon: 'hotel',
      detail: 'Limmat Village Guesthouse • 16:30',
    },
    {
      title: 'MAR 25 - FREE DAY',
      icon: 'location_on',
      detail: 'Explore Old Town',
    },
    {
      title: 'MAR 26 - FREE DAY',
      icon: 'directions_boat',
      detail: 'Lake Zurich Cruise',
    },
  ]);

  setBookingMode(mode: BookingMode): void {
    this.bookingMode.set(mode);
  }

  setTripType(tripType: TripType): void {
    this.tripType.set(tripType);
  }

  selectCategory(key: string): void {
    this.activeCategory.set(key);
  }

  selectFlight(flight: Flight): void {
    this.selectedFlightSummary.set(flight.summary);
  }
}
