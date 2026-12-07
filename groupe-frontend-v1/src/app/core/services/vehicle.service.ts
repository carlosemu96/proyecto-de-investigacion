import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { Vehicle, MileageReading, MOCK_VEHICLES } from '../models/vehicle.model';

@Injectable({ providedIn: 'root' })
export class VehicleService {
  private apiUrl = `${environment.apiUrl}/vehicles`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<Vehicle[]> {
    if (environment.useMockData) return of(MOCK_VEHICLES);
    return this.http.get<Vehicle[]>(this.apiUrl);
  }

  getById(id: string): Observable<Vehicle> {
    if (environment.useMockData) {
      return of(MOCK_VEHICLES.find(v => v.id === id) ?? MOCK_VEHICLES[0]);
    }
    return this.http.get<Vehicle>(`${this.apiUrl}/${id}`);
  }

  create(vehicle: Omit<Vehicle, 'id'>): Observable<Vehicle> {
    if (environment.useMockData) {
      return of({ ...vehicle, id: Date.now().toString() });
    }
    return this.http.post<Vehicle>(this.apiUrl, vehicle);
  }

  update(id: string, vehicle: Vehicle): Observable<Vehicle> {
    if (environment.useMockData) return of(vehicle);
    return this.http.put<Vehicle>(`${this.apiUrl}/${id}`, vehicle);
  }

  delete(id: string): Observable<void> {
    if (environment.useMockData) return of(void 0);
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  /** Historial de lecturas del odómetro (HU-04) */
  getMileage(id: string): Observable<MileageReading[]> {
    if (environment.useMockData) {
      const v = MOCK_VEHICLES.find(x => x.id === id) ?? MOCK_VEHICLES[0];
      return of(v.mileageReadings ?? [{ date: new Date().toISOString().slice(0, 10), mileage: v.currentMileage }]);
    }
    return this.http.get<MileageReading[]>(`${this.apiUrl}/${id}/mileage`);
  }

  /** Registra una nueva lectura; el servidor valida que no sea menor que la anterior */
  addMileage(id: string, reading: { date?: string; mileage: number }): Observable<Vehicle> {
    if (environment.useMockData) {
      const v = MOCK_VEHICLES.find(x => x.id === id) ?? MOCK_VEHICLES[0];
      const date = reading.date || new Date().toISOString().slice(0, 10);
      v.mileageReadings = [...(v.mileageReadings ?? []), { date, mileage: reading.mileage }];
      v.currentMileage = Math.max(v.currentMileage, reading.mileage);
      return of(v);
    }
    return this.http.post<Vehicle>(`${this.apiUrl}/${id}/mileage`, reading);
  }
}
