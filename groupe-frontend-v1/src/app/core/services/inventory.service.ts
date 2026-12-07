import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { environment } from 'environments/environment';
import { MOCK_SPARE_PARTS } from '../models/spare-part.model';
import { ConsumptionAnalysis, InventorySettings, PartPlanning, StockStatus } from '../models/inventory.model';

/** EOQ, punto de reorden, semáforo y análisis de consumo */
@Injectable({ providedIn: 'root' })
export class InventoryService {
  private apiUrl = `${environment.apiUrl}/inventory`;

  constructor(private http: HttpClient) {}

  getPlanning(): Observable<PartPlanning[]> {
    if (environment.useMockData) {
      // Sin backend no hay historial de consumo: el semáforo usa el stock mínimo.
      return of(MOCK_SPARE_PARTS.map(p => {
        const yellow = p.minStock + Math.max(1, Math.ceil(p.minStock * 0.5));
        const status: StockStatus = p.stock <= p.minStock ? 'RED' : p.stock <= yellow ? 'YELLOW' : 'GREEN';
        return {
          sparePartId: p.id, sku: p.sku, name: p.name, category: p.category, brand: p.brand, stock: p.stock,
          minStock: p.minStock, unitCost: p.unitCost, hasDemand: false, consumedUnits: 0, analysisDays: 365,
          annualDemand: 0, dailyDemand: 0, demandStdDev: 0, leadTimeDays: 7, orderCost: 20,
          holdingCost: p.unitCost * 0.25, eoq: null, ordersPerYear: null, cycleDays: null, safetyStock: 0,
          reorderPoint: p.minStock, yellowLimit: yellow, coverageDays: null, daysUntilReorder: null,
          reorderDate: null, annualOrderingCost: null, annualHoldingCost: null, annualTotalCost: null,
          suggestedOrder: Math.max(1, 2 * Math.max(p.minStock, 1) - p.stock), status,
          statusLabel: status === 'RED' ? 'Pedir ya' : status === 'YELLOW' ? 'Preparar pedido' : 'Stock suficiente',
          recommendation: 'Modo sin backend: semáforo según stock mínimo.'
        } as PartPlanning;
      }));
    }
    return this.http.get<PartPlanning[]>(`${this.apiUrl}/planning`);
  }

  getSettings(): Observable<InventorySettings> {
    if (environment.useMockData) {
      return of({ orderCost: 20, holdingRate: 0.25, defaultLeadTimeDays: 7, serviceLevel: 0.95, analysisDays: 365 });
    }
    return this.http.get<InventorySettings>(`${this.apiUrl}/settings`);
  }

  updateSettings(settings: InventorySettings): Observable<InventorySettings> {
    if (environment.useMockData) return of(settings);
    return this.http.put<InventorySettings>(`${this.apiUrl}/settings`, settings);
  }

  getConsumption(from = '', to = '', top = 10): Observable<ConsumptionAnalysis> {
    if (environment.useMockData) {
      return of({
        from, to, topVehicles: top, totalOrders: 0, recurrentOrders: 0, recurrentOrdersShare: 0,
        vehicles: [], parts: [], abc: []
      });
    }
    let params = new HttpParams().set('top', String(top));
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<ConsumptionAnalysis>(`${this.apiUrl}/consumption`, { params });
  }
}
