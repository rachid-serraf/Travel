import { HttpErrorResponse } from '@angular/common/http';

interface ApiErrorBody {
  status?: number;
  error?: string;
  message?: string;
  fields?: Record<string, string>;
}

export function getApiErrorMessage(error: unknown, fallback: string): string {
  if (!(error instanceof HttpErrorResponse)) {
    return error instanceof Error && error.message ? error.message : fallback;
  }

  const body = extractBody(error.error);
  switch (error.status) {
    case 0:
      return 'Cannot reach the server. Check your connection and try again.';
    case 401:
      return 'Your session has expired. Please sign in again.';
    case 403:
      return 'Admin access is required to use this feature.';
    case 404:
      return body?.message || 'The requested payment method was not found.';
    case 409:
      return body?.message || 'The request conflicts with the current data.';
    default:
      break;
  }

  const fieldMessage = body?.fields ? formatFieldErrors(body.fields) : '';
  if (fieldMessage) {
    return body?.message ? `${body.message}: ${fieldMessage}` : fieldMessage;
  }
  if (body?.message) {
    return body.message;
  }
  if (error.status >= 500) {
    return 'The server could not complete the request. Please try again.';
  }
  return fallback;
}

function extractBody(error: unknown): ApiErrorBody | null {
  return error && typeof error === 'object' ? (error as ApiErrorBody) : null;
}

function formatFieldErrors(fields: Record<string, string>): string {
  return Object.entries(fields)
    .filter(([, message]) => !!message)
    .map(([field, message]) => `${field}: ${message}`)
    .join(' ');
}
