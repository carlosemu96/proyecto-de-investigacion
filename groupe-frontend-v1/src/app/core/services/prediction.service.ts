import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import {
  MOCK_PREDICTIONS, MOCK_SETTINGS, MOCK_VEHICLE_RISKS,
  Prediction, PredictionSettings, RiskLevel, VehicleRisk
} from '../models/prediction.model';

/** Análisis predictivo: próximos mantenimientos e índice de riesgo (HU-09 / HU-10) */
@Injectable({ providedIn: 'root' })
export class PredictionService {
  private apiUrl = `${environment.apiUrl}/predictions`;

  constructor(private http: HttpClient) {}

  getAll(vehicleId?: string, level?: RiskLevel): Observable<Prediction[]> {
    if (environment.useMockData) {
      return of(MOCK_PREDICTIONS.filter(p =>
        (!vehicleId || p.vehicleId === vehicleId) && (!level || p.riskLevel === level)));
    }
    let params = new HttpParams();
    if (vehicleId) params = params.set('vehicleId', vehicleId);
    if (level) params = params.set('level', level);
    return this.http.get<Prediction[]>(this.apiUrl, { params });
  }

  getVehicleRisks(): Observable<VehicleRisk[]> {
    if (environment.useMockData) return of(MOCK_VEHICLE_RISKS);
    return this.http.get<VehicleRisk[]>(`${this.apiUrl}/vehicles`);
  }

  recalculate(): Observable<{ predictions: number; alertsCreated: number }> {
    if (environment.useMockData) return of({ predictions: MOCK_PREDICTIONS.length, alertsCreated: 0 });
    return this.http.post<{ predictions: number; alertsCreated: number }>(`${this.apiUrl}/recalculate`, null);
  }

  getSettings(): Observable<PredictionSettings> {
    if (environment.useMockData) return of(MOCK_SETTINGS);
    return this.http.get<PredictionSettings>(`${this.apiUrl}/settings`);
  }

  updateSettings(settings: PredictionSettings): Observable<PredictionSettings> {
    if (environment.useMockData) {
      Object.assign(MOCK_SETTINGS, settings);
      return of(MOCK_SETTINGS);
    }
    return this.http.put<PredictionSettings>(`${this.apiUrl}/settings`, settings);
  }
}
