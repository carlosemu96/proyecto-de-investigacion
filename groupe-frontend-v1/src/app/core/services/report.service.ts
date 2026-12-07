import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from 'environments/environment';

export type ReportKind = 'maintenance' | 'kpis' | 'parts' | 'kardex' | 'model' | 'inventory' | 'consumption';
export type ReportFormat = 'pdf' | 'xlsx';

export interface ReportFilters {
  from?: string;
  to?: string;
  vehicleId?: string;
  maintenanceType?: string;
  /** Reporte de un solo repuesto (producto) */
  sparePartId?: string;
  /** Categoría del catálogo (reporte de consumo) */
  category?: string;
}

/** Descarga de reportes PDF y hoja de cálculo generados por el servidor (HU-13) */
@Injectable({ providedIn: 'root' })
export class ReportService {
  private apiUrl = `${environment.apiUrl}/reports`;

  constructor(private http: HttpClient) {}

  download(kind: ReportKind, format: ReportFormat, filters: ReportFilters): Observable<void> {
    if (environment.useMockData) {
      return throwError(() => new Error('La exportación PDF/Excel está disponible con el backend real (modo real).'));
    }
    let params = new HttpParams().set('format', format);
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get(`${this.apiUrl}/${kind}`, { params, responseType: 'blob', observe: 'response' }).pipe(
      map(response => {
        const disposition = response.headers.get('Content-Disposition') ?? '';
        const match = /filename="?([^";]+)"?/.exec(disposition);
        const filename = match?.[1] ?? `reporte-${kind}.${format}`;
        const blob = response.body as Blob;
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        a.click();
        URL.revokeObjectURL(url);
      })
    );
  }
}
