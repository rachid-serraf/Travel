import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

export type PaymentProvider = 'STRIPE' | 'PAYPAL';

export interface PaymentMethod {
  id: string;
  userId: string;
  provider: PaymentProvider;
  providerMethodId: string;
  label: string | null;
  default: boolean;
  createdAt: string;
  updatedAt: string;
}

interface PaymentMethodApiResponse {
  id: string;
  userId: string;
  provider: PaymentProvider;
  providerMethodId: string;
  label?: string | null;
  default?: boolean;
  isDefault?: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SavePaymentMethodRequest {
  userId: string;
  provider: PaymentProvider;
  providerMethodId: string;
  label?: string | null;
  default?: boolean;
}

export interface UpdatePaymentMethodRequest {
  label?: string | null;
  default?: boolean;
}

@Injectable({ providedIn: 'root' })
export class PaymentMethodService {
  private readonly http = inject(HttpClient);

  listByUser(userId: string): Observable<PaymentMethod[]> {
    const params = new HttpParams().set('userId', userId);
    return this.http
      .get<PaymentMethodApiResponse[]>('/api/payments/methods', { params })
      .pipe(map((methods) => methods.map(normalizePaymentMethod)));
  }

  getById(id: string): Observable<PaymentMethod> {
    return this.http
      .get<PaymentMethodApiResponse>(`/api/payments/methods/${id}`)
      .pipe(map(normalizePaymentMethod));
  }

  create(request: SavePaymentMethodRequest): Observable<PaymentMethod> {
    return this.http
      .post<PaymentMethodApiResponse>('/api/payments/methods', request)
      .pipe(map(normalizePaymentMethod));
  }

  update(id: string, request: UpdatePaymentMethodRequest): Observable<PaymentMethod> {
    return this.http
      .patch<PaymentMethodApiResponse>(`/api/payments/methods/${id}`, request)
      .pipe(map(normalizePaymentMethod));
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`/api/payments/methods/${id}`);
  }
}

function normalizePaymentMethod(raw: PaymentMethodApiResponse): PaymentMethod {
  return {
    id: raw.id,
    userId: raw.userId,
    provider: raw.provider,
    providerMethodId: raw.providerMethodId,
    label: raw.label ?? null,
    default: raw.default ?? raw.isDefault ?? false,
    createdAt: raw.createdAt,
    updatedAt: raw.updatedAt,
  };
}
