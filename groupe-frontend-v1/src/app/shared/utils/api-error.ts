import { HttpErrorResponse } from '@angular/common/http';

/** Extrae el mensaje de error devuelto por la API (GlobalExceptionHandler) o un texto por defecto. */
export function apiErrorMessage(error: unknown, fallback: string): string {
  if (error instanceof HttpErrorResponse) {
    const body = error.error as { message?: string } | null;
    if (body && typeof body === 'object' && body.message) return body.message;
    if (error.status === 0) return 'No hay conexión con el servidor';
    if (error.status === 403) return 'No tiene permisos para realizar esta operación';
  }
  if (error instanceof Error && error.message) return error.message;
  return fallback;
}
