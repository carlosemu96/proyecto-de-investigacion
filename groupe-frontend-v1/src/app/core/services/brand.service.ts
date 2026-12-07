import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { environment } from 'environments/environment';
import { Brand, MOCK_BRANDS, brandKey } from '../models/spare-part.model';

/** Catálogo estandarizado de marcas de repuestos */
@Injectable({ providedIn: 'root' })
export class BrandService {
  private apiUrl = `${environment.apiUrl}/brands`;

  constructor(private http: HttpClient) {}

  getAll(activeOnly = false): Observable<Brand[]> {
    if (environment.useMockData) return of(MOCK_BRANDS.filter(b => !activeOnly || b.active));
    return this.http.get<Brand[]>(this.apiUrl, { params: new HttpParams().set('activeOnly', activeOnly) });
  }

  create(name: string): Observable<Brand> {
    if (environment.useMockData) {
      const existing = MOCK_BRANDS.find(b => b.normalizedKey === brandKey(name));
      if (existing) return throwError(() => new Error(`La marca ya existe en el catálogo como "${existing.name}"`));
      const brand: Brand = { id: Date.now().toString(), name: name.trim().replace(/\s+/g, ' '), normalizedKey: brandKey(name), active: true };
      MOCK_BRANDS.push(brand);
      return of(brand);
    }
    return this.http.post<Brand>(this.apiUrl, { name });
  }

  update(id: string, changes: { name?: string; active?: boolean }): Observable<Brand> {
    if (environment.useMockData) {
      const brand = MOCK_BRANDS.find(b => b.id === id) ?? MOCK_BRANDS[0];
      Object.assign(brand, changes);
      return of(brand);
    }
    return this.http.put<Brand>(`${this.apiUrl}/${id}`, changes);
  }

  delete(id: string): Observable<void> {
    if (environment.useMockData) {
      const index = MOCK_BRANDS.findIndex(b => b.id === id);
      if (index >= 0) MOCK_BRANDS.splice(index, 1);
      return of(void 0);
    }
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}
