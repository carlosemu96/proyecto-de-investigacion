import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { DashboardSummary, MOCK_DASHBOARD_SUMMARY } from '../models/dashboard-summary.model';
import { KpiResponse, MOCK_KPIS } from '../models/prediction.model';

@Injectable({ providedIn: 'root' })
export class DashboardService {
  private apiUrl = `${environment.apiUrl}/dashboard`;

  constructor(private http: HttpClient) {}

  getSummary(): Observable<DashboardSummary> {
    if (environment.useMockData) return of(MOCK_DASHBOARD_SUMMARY);
    return this.http.get<DashboardSummary>(`${this.apiUrl}/summary`);
  }

  /** Indicadores clave (disponibilidad, MTBF, MTTR, % planificado, frecuencia de fallas) del periodo */
  getKpis(from?: string, to?: string): Observable<KpiResponse> {
    if (environment.useMockData) return of(MOCK_KPIS);
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<KpiResponse>(`${this.apiUrl}/kpis`, { params });
  }
}
