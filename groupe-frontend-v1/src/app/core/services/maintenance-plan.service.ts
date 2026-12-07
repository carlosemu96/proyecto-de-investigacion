import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { MaintenancePlan, MOCK_PLANS } from '../models/prediction.model';

/** Planes de mantenimiento por componente (HU-08) */
@Injectable({ providedIn: 'root' })
export class MaintenancePlanService {
  private apiUrl = `${environment.apiUrl}/maintenance-plans`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<MaintenancePlan[]> {
    if (environment.useMockData) return of(MOCK_PLANS);
    return this.http.get<MaintenancePlan[]>(this.apiUrl);
  }

  create(plan: Omit<MaintenancePlan, 'id'>): Observable<MaintenancePlan> {
    if (environment.useMockData) {
      const created = { ...plan, id: Date.now().toString() };
      MOCK_PLANS.push(created);
      return of(created);
    }
    return this.http.post<MaintenancePlan>(this.apiUrl, plan);
  }

  update(id: string, plan: MaintenancePlan): Observable<MaintenancePlan> {
    if (environment.useMockData) {
      const index = MOCK_PLANS.findIndex(p => p.id === id);
      if (index >= 0) MOCK_PLANS[index] = { ...plan, id };
      return of({ ...plan, id });
    }
    return this.http.put<MaintenancePlan>(`${this.apiUrl}/${id}`, plan);
  }

  delete(id: string): Observable<void> {
    if (environment.useMockData) {
      const index = MOCK_PLANS.findIndex(p => p.id === id);
      if (index >= 0) MOCK_PLANS.splice(index, 1);
      return of(void 0);
    }
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
