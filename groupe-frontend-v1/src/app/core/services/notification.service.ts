import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { environment } from 'environments/environment';
import {
  CustomerNotification, NotificationRunSummary, WhatsappMessage
} from '../models/notification.model';

/** Avisos de mantenimiento a los clientes (correo y WhatsApp) */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private apiUrl = `${environment.apiUrl}/notifications`;

  constructor(private http: HttpClient) {}

  getAll(filters: { customerId?: string; vehicleId?: string; status?: string; channel?: string; from?: string; to?: string } = {}):
    Observable<CustomerNotification[]> {
    if (environment.useMockData) return of([]);
    let params = new HttpParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get<CustomerNotification[]>(this.apiUrl, { params });
  }

  status(): Observable<{ mailConfigured: boolean }> {
    if (environment.useMockData) return of({ mailConfigured: false });
    return this.http.get<{ mailConfigured: boolean }>(`${this.apiUrl}/status`);
  }

  /** Revisa todas las predicciones y envía los avisos pendientes */
  run(): Observable<NotificationRunSummary> {
    if (environment.useMockData) {
      return of({ evaluatedVehicles: 0, sent: 0, simulated: 0, failed: 0, skippedNoContact: 0 });
    }
    return this.http.post<NotificationRunSummary>(`${this.apiUrl}/run`, null);
  }

  sendEmail(vehicleId: string): Observable<CustomerNotification> {
    if (environment.useMockData) {
      return throwError(() => new Error('El envío de correos requiere el backend.'));
    }
    return this.http.post<CustomerNotification>(`${this.apiUrl}/vehicles/${vehicleId}/email`, null);
  }

  whatsapp(vehicleId: string): Observable<WhatsappMessage> {
    if (environment.useMockData) {
      return throwError(() => new Error('El mensaje de WhatsApp requiere el backend.'));
    }
    return this.http.post<WhatsappMessage>(`${this.apiUrl}/vehicles/${vehicleId}/whatsapp`, null);
  }
}
