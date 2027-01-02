import { HttpErrorResponse } from '@angular/common/http';
import { getApiErrorMessage } from './payment-method-error';

describe('getApiErrorMessage', () => {
  it('uses backend validation field errors', () => {
    const error = new HttpErrorResponse({
      status: 400,
      error: { message: 'Request validation failed', fields: { userId: 'must be a UUID' } },
    });

    expect(getApiErrorMessage(error, 'fallback')).toBe(
      'Request validation failed: userId: must be a UUID',
    );
  });

  it('maps status codes to friendly messages', () => {
    expect(
      getApiErrorMessage(new HttpErrorResponse({ status: 403, error: {} }), 'fallback'),
    ).toContain('Admin access');
    expect(
      getApiErrorMessage(new HttpErrorResponse({ status: 0, error: null }), 'fallback'),
    ).toContain('Cannot reach the server');
    expect(
      getApiErrorMessage(new HttpErrorResponse({ status: 500, error: {} }), 'fallback'),
    ).toContain('server could not complete');
  });
});
