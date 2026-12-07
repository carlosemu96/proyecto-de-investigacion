import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { environment } from 'environments/environment';
import { SparePart, MOCK_SPARE_PARTS, PART_CATEGORIES, PartCategoryOption, brandKey } from '../models/spare-part.model';
import { KardexResponse, StockMovement, StockMovementRequest, movementTypeOption } from '../models/stock-movement.model';

/** Movimientos del kardex en modo sin backend */
const MOCK_MOVEMENTS: StockMovement[] = [];

@Injectable({ providedIn: 'root' })
export class SparePartService {
  private apiUrl = `${environment.apiUrl}/spare-parts`;

  constructor(private http: HttpClient) {}

  /** Inventario filtrado por una o varias categorías y, opcionalmente, por marca */
  getAll(categories: string[] = [], brand = ''): Observable<SparePart[]> {
    const normalizedCategories = this.normalizeCategories(categories);
    if (environment.useMockData) {
      const parts = MOCK_SPARE_PARTS.filter(part =>
        (!normalizedCategories.length || normalizedCategories.includes(part.category)) &&
        (!brand || brandKey(part.brand) === brandKey(brand)));
      return of(parts);
    }

    let params = new HttpParams();
    normalizedCategories.forEach(category => {
      params = params.append('categories', category);
    });
    if (brand) params = params.set('brand', brand);
    return this.http.get<SparePart[]>(this.apiUrl, { params });
  }

  /** Catálogo estandarizado de categorías (código y etiqueta) */
  getCategoryCatalog(): Observable<PartCategoryOption[]> {
    if (environment.useMockData) return of(PART_CATEGORIES);
    return this.http.get<PartCategoryOption[]>(`${this.apiUrl}/category-catalog`);
  }

  /** Marcas asignadas a algún repuesto */
  getUsedBrands(): Observable<string[]> {
    if (environment.useMockData) {
      return of(Array.from(new Set(MOCK_SPARE_PARTS.map(p => p.brand).filter((b): b is string => !!b))).sort());
    }
    return this.http.get<string[]>(`${this.apiUrl}/brands`);
  }

  getCategories(): Observable<string[]> {
    if (environment.useMockData) {
      const categories = Array.from(new Set(
        MOCK_SPARE_PARTS
          .map(part => part.category?.trim())
          .filter((category): category is string => !!category)
      )).sort();
      return of(categories);
    }
    return this.http.get<string[]>(`${this.apiUrl}/categories`);
  }

  getById(id: string): Observable<SparePart> {
    if (environment.useMockData) {
      return of(MOCK_SPARE_PARTS.find(p => p.id === id) ?? MOCK_SPARE_PARTS[0]);
    }
    return this.http.get<SparePart>(`${this.apiUrl}/${id}`);
  }

  getLowStock(): Observable<SparePart[]> {
    if (environment.useMockData) {
      return of(MOCK_SPARE_PARTS.filter(p => p.stock < p.minStock));
    }
    return this.http.get<SparePart[]>(`${this.apiUrl}/low-stock`);
  }

  create(part: Omit<SparePart, 'id'>): Observable<SparePart> {
    if (environment.useMockData) {
      const created = { ...part, id: Date.now().toString() };
      MOCK_SPARE_PARTS.push(created);
      return of(created);
    }
    return this.http.post<SparePart>(this.apiUrl, part);
  }

  update(id: string, part: SparePart): Observable<SparePart> {
    if (environment.useMockData) {
      const index = MOCK_SPARE_PARTS.findIndex(p => p.id === id);
      if (index >= 0) MOCK_SPARE_PARTS[index] = { ...part, id };
      return of(part);
    }
    return this.http.put<SparePart>(`${this.apiUrl}/${id}`, part);
  }

  adjustStock(id: string, delta: number): Observable<SparePart> {
    if (environment.useMockData) {
      const part = MOCK_SPARE_PARTS.find(p => p.id === id) ?? MOCK_SPARE_PARTS[0];
      return of({ ...part, stock: part.stock + delta });
    }
    return this.http.patch<SparePart>(`${this.apiUrl}/${id}/stock?delta=${delta}`, null);
  }

  /** Kardex valorizado del repuesto en el periodo (promedio ponderado) */
  getKardex(id: string, from = '', to = ''): Observable<KardexResponse> {
    if (environment.useMockData) {
      const part = MOCK_SPARE_PARTS.find(p => p.id === id) ?? MOCK_SPARE_PARTS[0];
      this.ensureMockInitial(part);
      const all = MOCK_MOVEMENTS.filter(m => m.sparePartId === part.id);
      const before = all.filter(m => from && m.date < from);
      const inPeriod = all.filter(m => (!from || m.date >= from) && (!to || m.date <= to));
      const opening = before[before.length - 1];
      const last = inPeriod[inPeriod.length - 1];
      const sum = (list: StockMovement[], inbound: boolean, key: 'quantity' | 'totalCost') => list
        .filter(m => (movementTypeOption(m.type)?.inbound ?? true) === inbound)
        .reduce((acc, m) => acc + m[key], 0);
      return of({
        part: { ...part },
        from: from || null,
        to: to || null,
        openingQuantity: opening?.balanceQuantity ?? 0,
        openingValue: opening?.balanceValue ?? 0,
        totalIn: sum(inPeriod, true, 'quantity'),
        totalOut: sum(inPeriod, false, 'quantity'),
        totalInValue: sum(inPeriod, true, 'totalCost'),
        totalOutValue: sum(inPeriod, false, 'totalCost'),
        closingQuantity: last?.balanceQuantity ?? opening?.balanceQuantity ?? 0,
        closingAverageCost: last?.averageCost ?? part.unitCost,
        closingValue: last?.balanceValue ?? opening?.balanceValue ?? 0,
        movements: inPeriod
      });
    }
    let params = new HttpParams();
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<KardexResponse>(`${this.apiUrl}/${id}/kardex`, { params });
  }

  /** Registra una compra, devolución a proveedor o ajuste manual */
  registerMovement(id: string, request: StockMovementRequest): Observable<StockMovement> {
    if (environment.useMockData) {
      const part = MOCK_SPARE_PARTS.find(p => p.id === id) ?? MOCK_SPARE_PARTS[0];
      this.ensureMockInitial(part);
      const inbound = movementTypeOption(request.type)?.inbound ?? true;
      if (!inbound && request.quantity > part.stock) {
        return throwError(() => ({ error: { message: `Stock insuficiente: disponible ${part.stock}` } }));
      }
      const cost = request.type === 'PURCHASE' && request.unitCost != null ? request.unitCost : part.unitCost;
      const newStock = part.stock + (inbound ? request.quantity : -request.quantity);
      const average = request.type === 'PURCHASE' && newStock > 0
        ? (part.stock * part.unitCost + request.quantity * cost) / newStock
        : part.unitCost;
      const movement = this.mockMovement(part, request.type, request.quantity, cost, newStock, average,
        request.date || new Date().toISOString().slice(0, 10), request);
      part.stock = newStock;
      part.unitCost = Math.round(average * 100) / 100;
      return of(movement);
    }
    return this.http.post<StockMovement>(`${this.apiUrl}/${id}/movements`, request);
  }

  /** Movimientos de todos los repuestos (o de una orden de mantenimiento) */
  getMovements(filters: { from?: string; to?: string; type?: string; sparePartId?: string; maintenanceRecordId?: string } = {}): Observable<StockMovement[]> {
    if (environment.useMockData) {
      return of(MOCK_MOVEMENTS.filter(m =>
        (!filters.sparePartId || m.sparePartId === filters.sparePartId) &&
        (!filters.maintenanceRecordId || m.maintenanceRecordId === filters.maintenanceRecordId) &&
        (!filters.type || m.type === filters.type) &&
        (!filters.from || m.date >= filters.from) &&
        (!filters.to || m.date <= filters.to)).reverse());
    }
    let params = new HttpParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get<StockMovement[]>(`${environment.apiUrl}/stock-movements`, { params });
  }

  private ensureMockInitial(part: SparePart): void {
    if (MOCK_MOVEMENTS.some(m => m.sparePartId === part.id)) return;
    const date = new Date(Date.now() - 90 * 86400000).toISOString().slice(0, 10);
    this.mockMovement(part, 'INITIAL', part.stock, part.unitCost, part.stock, part.unitCost, date,
      { type: 'INITIAL', quantity: part.stock, notes: 'Saldo inicial al activar el kardex' });
  }

  private mockMovement(part: SparePart, type: StockMovement['type'], quantity: number, unitCost: number,
                       balance: number, average: number, date: string, request: StockMovementRequest): StockMovement {
    const round = (v: number) => Math.round(v * 100) / 100;
    const movement: StockMovement = {
      id: `${Date.now()}-${MOCK_MOVEMENTS.length}`,
      sparePartId: part.id,
      sku: part.sku,
      partName: part.name,
      date,
      createdAt: new Date().toISOString(),
      type,
      quantity,
      unitCost: round(unitCost),
      totalCost: round(unitCost * quantity),
      balanceQuantity: balance,
      averageCost: round(average),
      balanceValue: round(balance * average),
      reference: request.reference,
      supplier: request.supplier,
      notes: request.notes,
      user: 'demo'
    };
    MOCK_MOVEMENTS.push(movement);
    return movement;
  }

  delete(id: string): Observable<void> {
    if (environment.useMockData) return of(void 0);
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  private normalizeCategories(categories: string[]): string[] {
    return Array.from(new Set(
      categories
        .map(category => category.trim())
        .filter(category => !!category)
    ));
  }
}
