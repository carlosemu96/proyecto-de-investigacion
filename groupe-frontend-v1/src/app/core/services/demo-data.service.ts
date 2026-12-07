import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { environment } from 'environments/environment';

export interface DemoScenario {
  plate: string;
  vehicle: string;
  scenario: string;
}

export interface DemoCustomerScenario {
  name: string;
  scenario: string;
  plates: string;
}

export interface DemoDataStatus {
  loaded: boolean;
  vehicles: number;
  parts: number;
  customers?: number;
  scenarios: DemoScenario[];
  customerScenarios?: DemoCustomerScenario[];
}

/** Carga y eliminación de los datos de prueba (prefijo DEMO-) */
@Injectable({ providedIn: 'root' })
export class DemoDataService {
  private apiUrl = `${environment.apiUrl}/demo-data`;

  constructor(private http: HttpClient) {}

  status(): Observable<DemoDataStatus> {
    if (environment.useMockData) {
      return of({ loaded: false, vehicles: 0, parts: 0, customers: 0, scenarios: [], customerScenarios: [] });
    }
    return this.http.get<DemoDataStatus>(this.apiUrl);
  }

  load(): Observable<Record<string, unknown>> {
    if (environment.useMockData) {
      return throwError(() => new Error('Los datos de prueba se generan en el backend (modo real).'));
    }
    return this.http.post<Record<string, unknown>>(this.apiUrl, null);
  }

  remove(): Observable<Record<string, unknown>> {
    if (environment.useMockData) return of({});
    return this.http.delete<Record<string, unknown>>(this.apiUrl);
  }
}
