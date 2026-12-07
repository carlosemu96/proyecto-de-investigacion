import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { shareReplay } from 'rxjs/operators';
import { environment } from 'environments/environment';

/** Marca de vehículo con sus modelos */
export interface CatalogBrand {
  brand: string;
  models: string[];
}

/** Catálogo de marcas y modelos de vehículos (se carga una sola vez) */
@Injectable({ providedIn: 'root' })
export class VehicleCatalogService {
  private catalog$?: Observable<CatalogBrand[]>;

  constructor(private http: HttpClient) {}

  getCatalog(): Observable<CatalogBrand[]> {
    if (!this.catalog$) {
      const url = environment.useMockData ? 'assets/vehicle-catalog.json' : `${environment.apiUrl}/vehicle-catalog`;
      this.catalog$ = this.http.get<CatalogBrand[]>(url).pipe(shareReplay(1));
    }
    return this.catalog$;
  }
}
