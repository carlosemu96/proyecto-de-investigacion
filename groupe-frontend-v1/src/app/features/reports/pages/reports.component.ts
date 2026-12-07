import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTableModule } from '@angular/material/table';
import { MatDividerModule } from '@angular/material/divider';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatTooltipModule } from '@angular/material/tooltip';

import { MaintenanceService } from '../../../core/services/maintenance.service';
import { VehicleService } from '../../../core/services/vehicle.service';
import { MaintenanceRecord, MAINTENANCE_TYPE_LABELS } from '../../../core/models/maintenance-record.model';
import { ReportFormat, ReportKind, ReportService } from '../../../core/services/report.service';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { Vehicle } from '../../../core/models/vehicle.model';
import { LoadingSpinnerComponent } from '../../../shared/components/loading-spinner.component';
import { DateRangeFilterComponent } from '../../../shared/components/date-range-filter.component';
import { SparePartService } from '../../../core/services/spare-part.service';
import { PART_CATEGORIES, PartCategoryOption, SparePart, brandKey, categoryLabel } from '../../../core/models/spare-part.model';

@Component({
  selector: 'app-reports',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatTableModule,
    MatDividerModule,
    MatSnackBarModule,
    MatAutocompleteModule,
    MatTooltipModule,
    LoadingSpinnerComponent,
    DateRangeFilterComponent
  ],
  template: `
    <div class="space-y-6">

      <div>
        <h1 class="text-2xl font-bold text-gray-900">Reportes</h1>
        <p class="text-gray-600">Genere y exporte reportes de mantenimiento</p>
      </div>

      <mat-card>
        <mat-card-header>
          <mat-card-title>Filtros del Reporte</mat-card-title>
        </mat-card-header>
        <mat-card-content class="mt-4">
          <div class="grid grid-cols-1 md:grid-cols-4 gap-4">

            <app-date-range-filter class="md:col-span-2" label="Periodo"
                                   [from]="filterFrom" [to]="filterTo"
                                   (rangeChange)="filterFrom = $event.from; filterTo = $event.to" />

            <mat-form-field class="w-full">
              <mat-label>Vehículo</mat-label>
              <mat-select [(ngModel)]="filterVehicle">
                <mat-option value="">Todos los vehículos</mat-option>
                <mat-option *ngFor="let v of vehicles" [value]="v.id">
                  {{ v.brand }} {{ v.model }} ({{ v.plate }})
                </mat-option>
              </mat-select>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Tipo</mat-label>
              <mat-select [(ngModel)]="filterType">
                <mat-option value="">Todos los tipos</mat-option>
                <mat-option value="PREVENTIVE">Preventivo</mat-option>
                <mat-option value="PREDICTIVE">Predictivo</mat-option>
                <mat-option value="CORRECTIVE">Correctivo</mat-option>
              </mat-select>
            </mat-form-field>

            <mat-form-field class="w-full md:col-span-2">
              <mat-label>Repuesto (producto)</mat-label>
              <input matInput [(ngModel)]="partSearch" (ngModelChange)="onPartSearch()" [matAutocomplete]="partAuto"
                     placeholder="Buscar por SKU, nombre o marca" autocomplete="off" />
              <button *ngIf="selectedPart" matSuffix mat-icon-button type="button" matTooltip="Quitar repuesto" (click)="clearPart()">
                <mat-icon>close</mat-icon>
              </button>
              <mat-autocomplete #partAuto="matAutocomplete" [displayWith]="partDisplay" (optionSelected)="selectPart($event.option.value)">
                <mat-option *ngFor="let p of partOptions" [value]="p">
                  <span class="font-mono text-xs">{{ p.sku }}</span> · {{ p.name }}
                  <span class="text-xs text-gray-500">({{ p.brand || 'sin marca' }} · {{ label(p.category) }})</span>
                </mat-option>
              </mat-autocomplete>
              <mat-hint>Filtra las órdenes que usaron este repuesto y habilita el reporte por producto</mat-hint>
            </mat-form-field>

            <mat-form-field class="w-full">
              <mat-label>Categoría de repuesto</mat-label>
              <mat-select [(ngModel)]="filterCategory">
                <mat-option value="">Todas las categorías</mat-option>
                <mat-option *ngFor="let c of categories" [value]="c.code">{{ c.label }}</mat-option>
              </mat-select>
              <mat-hint>Aplica al reporte de consumo de repuestos</mat-hint>
            </mat-form-field>

          </div>

          <div class="flex gap-3 mt-4">
            <button mat-raised-button color="primary" (click)="generateReport()">
              <mat-icon>assessment</mat-icon> Generar Reporte
            </button>
            <button mat-stroked-button (click)="clearFilters()">
              <mat-icon>refresh</mat-icon> Limpiar
            </button>
          </div>
        </mat-card-content>
      </mat-card>

      <mat-card *ngIf="selectedPart">
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-green-600">inventory_2</mat-icon>
          <mat-card-title>Reporte por Repuesto: {{ selectedPart.name }}</mat-card-title>
          <mat-card-subtitle>{{ selectedPart.sku }} · {{ selectedPart.brand || 'Sin marca' }} · {{ label(selectedPart.category) }}</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-4">
          <div class="grid grid-cols-2 md:grid-cols-5 gap-4">
            <div><p class="text-xs text-gray-500">Unidades usadas</p><p class="text-xl font-bold">{{ partUnits }}</p></div>
            <div><p class="text-xs text-gray-500">Órdenes</p><p class="text-xl font-bold">{{ partOrders }}</p></div>
            <div><p class="text-xs text-gray-500">Costo estimado</p><p class="text-xl font-bold">{{ partUnits * selectedPart.unitCost | currency }}</p></div>
            <div><p class="text-xs text-gray-500">Existencia actual</p>
              <p class="text-xl font-bold" [ngClass]="selectedPart.stock <= selectedPart.minStock ? 'text-red-600' : ''">{{ selectedPart.stock }}</p></div>
            <div><p class="text-xs text-gray-500">Stock mínimo</p><p class="text-xl font-bold">{{ selectedPart.minStock }}</p></div>
          </div>
          <p class="text-xs text-gray-500 mt-2">Calculado con los filtros de periodo y vehículo. Pulse "Generar Reporte" para ver las órdenes.</p>
        </mat-card-content>
        <mat-card-actions class="flex gap-2 p-4">
          <button mat-raised-button color="primary" (click)="download('parts', 'pdf')" [disabled]="downloading">
            <mat-icon>picture_as_pdf</mat-icon> PDF del repuesto
          </button>
          <button mat-stroked-button (click)="download('parts', 'xlsx')" [disabled]="downloading">
            <mat-icon>grid_on</mat-icon> Excel del repuesto
          </button>
          <button mat-stroked-button (click)="download('kardex', 'pdf')" [disabled]="downloading">
            <mat-icon>receipt_long</mat-icon> Kardex PDF
          </button>
          <button mat-stroked-button (click)="download('kardex', 'xlsx')" [disabled]="downloading">
            <mat-icon>receipt_long</mat-icon> Kardex Excel
          </button>
        </mat-card-actions>
      </mat-card>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-blue-500">download</mat-icon>
          <mat-card-title>Descargar Reportes</mat-card-title>
          <mat-card-subtitle>PDF u hoja de cálculo (Excel) generados por el servidor con los filtros seleccionados</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-4">
          <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
            <div *ngFor="let k of reportKinds" class="border border-gray-200 rounded-lg p-4 flex flex-col gap-3">
              <div class="flex items-center gap-2">
                <mat-icon [ngClass]="k.color">{{ k.icon }}</mat-icon>
                <span class="font-medium">{{ k.label }}</span>
              </div>
              <p class="text-xs text-gray-500 flex-1">{{ k.description }}</p>
              <div class="flex gap-2">
                <button mat-stroked-button (click)="download(k.kind, 'pdf')" [disabled]="downloading">
                  <mat-icon>picture_as_pdf</mat-icon> PDF
                </button>
                <button mat-stroked-button (click)="download(k.kind, 'xlsx')" [disabled]="downloading">
                  <mat-icon>grid_on</mat-icon> Excel
                </button>
              </div>
            </div>
          </div>
        </mat-card-content>
      </mat-card>

      <mat-card *ngIf="reportData.length > 0">
        <mat-card-header>
          <mat-card-title>Vista Previa del Reporte ({{ reportData.length }} registros)</mat-card-title>
        </mat-card-header>
        <mat-card-content class="p-0 relative">
          <app-loading-spinner [loading]="loading" />

          <table mat-table [dataSource]="reportData" class="w-full">

            <ng-container matColumnDef="plate">
              <th mat-header-cell *matHeaderCellDef>Patente</th>
              <td mat-cell *matCellDef="let r">{{ vehiclePlate(r.vehicleId) }}</td>
            </ng-container>

            <ng-container matColumnDef="vehicle">
              <th mat-header-cell *matHeaderCellDef>Vehículo</th>
              <td mat-cell *matCellDef="let r">
                <ng-container *ngIf="vehicleFor(r.vehicleId) as vehicle; else unavailableVehicle">
                  <div class="font-medium">{{ vehicle.brand }} {{ vehicle.model }}</div>
                  <div class="text-xs text-gray-500">{{ vehicle.year }}</div>
                </ng-container>
                <ng-template #unavailableVehicle>No disponible</ng-template>
              </td>
            </ng-container>

            <ng-container matColumnDef="type">
              <th mat-header-cell *matHeaderCellDef>Tipo</th>
              <td mat-cell *matCellDef="let r">{{ typeLabels[r.type] || r.type }}</td>
            </ng-container>

            <ng-container matColumnDef="plannedDate">
              <th mat-header-cell *matHeaderCellDef>Fecha</th>
              <td mat-cell *matCellDef="let r">{{ r.plannedDate | date:'dd/MM/yyyy' }}</td>
            </ng-container>

            <ng-container matColumnDef="status">
              <th mat-header-cell *matHeaderCellDef>Estado</th>
              <td mat-cell *matCellDef="let r">{{ statusLabel(r.status) }}</td>
            </ng-container>

            <ng-container matColumnDef="totalCost">
              <th mat-header-cell *matHeaderCellDef>Costo</th>
              <td mat-cell *matCellDef="let r">{{ r.totalCost | currency }}</td>
            </ng-container>

            <ng-container matColumnDef="partQty">
              <th mat-header-cell *matHeaderCellDef>Cant. repuesto</th>
              <td mat-cell *matCellDef="let r">{{ quantityOf(r) }}</td>
            </ng-container>

            <ng-container matColumnDef="notes">
              <th mat-header-cell *matHeaderCellDef>Notas</th>
              <td mat-cell *matCellDef="let r" class="text-xs text-gray-500">{{ r.notes }}</td>
            </ng-container>

            <tr mat-header-row *matHeaderRowDef="visibleColumns"></tr>
            <tr mat-row *matRowDef="let row; columns: visibleColumns;"></tr>
          </table>
        </mat-card-content>

        <mat-divider></mat-divider>
        <mat-card-content class="p-4">
          <div class="flex gap-8 text-sm">
            <span><strong>Total de registros:</strong> {{ reportData.length }}</span>
            <span><strong>Costo total:</strong> {{ totalCost | currency }}</span>
          </div>
        </mat-card-content>

        <mat-card-actions class="flex gap-2 p-4">
          <button mat-stroked-button (click)="exportCSV()">
            <mat-icon>table_view</mat-icon> Exportar CSV
          </button>
          <button mat-stroked-button (click)="exportPDF()" [disabled]="downloading">
            <mat-icon>picture_as_pdf</mat-icon> Exportar PDF
          </button>
          <button mat-stroked-button (click)="download('maintenance', 'xlsx')" [disabled]="downloading">
            <mat-icon>grid_on</mat-icon> Exportar Excel
          </button>
        </mat-card-actions>
      </mat-card>

    </div>
  `
})
export class ReportsComponent implements OnInit, OnDestroy {
  allRecords: MaintenanceRecord[] = [];
  reportData: MaintenanceRecord[] = [];
  vehicles: Vehicle[] = [];
  loading = false;

  filterFrom = '';
  filterTo = '';
  filterVehicle = '';
  filterType = '';
  filterCategory = '';

  spareParts: SparePart[] = [];
  partOptions: SparePart[] = [];
  partSearch: string | SparePart = '';
  selectedPart: SparePart | null = null;
  categories: PartCategoryOption[] = PART_CATEGORIES;

  vehiclesById = new Map<string, Vehicle>();

  reportColumns = ['plate', 'vehicle', 'type', 'plannedDate', 'status', 'totalCost', 'notes'];
  typeLabels = MAINTENANCE_TYPE_LABELS;
  downloading = false;

  reportKinds: { kind: ReportKind; label: string; description: string; icon: string; color: string }[] = [
    { kind: 'maintenance', label: 'Mantenimientos', icon: 'build', color: 'text-orange-500',
      description: 'Órdenes del periodo con vehículo, tipo, estado, componentes, mecánico, kilometraje y costo.' },
    { kind: 'kpis', label: 'Indicadores', icon: 'insights', color: 'text-purple-500',
      description: 'Disponibilidad, MTBF, MTTR, % planificado, frecuencia de fallas e índice de riesgo por vehículo.' },
    { kind: 'parts', label: 'Consumo de repuestos', icon: 'inventory_2', color: 'text-green-600',
      description: 'Cantidades y costos de repuestos utilizados en las órdenes, con marca, stock actual y mínimo. Use la categoría para acotarlo.' },
    { kind: 'model', label: 'Precisión del modelo', icon: 'model_training', color: 'text-blue-600',
      description: 'Backtesting del modelo predictivo: MAE, RMSE, sesgo, % de aciertos, matriz de confusión y detalle por servicio.' },
    { kind: 'inventory', label: 'Inventario EOQ y semáforo', icon: 'traffic', color: 'text-amber-600',
      description: 'Lote económico (EOQ), stock de seguridad, punto de reorden, cobertura y pedido sugerido de cada repuesto. Use la categoría para acotarlo.' },
    { kind: 'consumption', label: 'Consumo por vehículos recurrentes', icon: 'swap_vert', color: 'text-teal-600',
      description: 'Vehículos con más órdenes y los repuestos que más entran y salen: rotación, clasificación ABC y semáforo.' }
  ];

  private destroy$ = new Subject<void>();

  constructor(
    private maintenanceService: MaintenanceService,
    private vehicleService: VehicleService,
    private reportService: ReportService,
    private sparePartService: SparePartService,
    private snackBar: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.vehicleService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(data => {
        this.vehicles = data;
        this.vehiclesById = new Map(data.map(vehicle => [vehicle.id, vehicle]));
      });

    this.maintenanceService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(data => this.allRecords = data);

    this.sparePartService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(parts => {
        this.spareParts = [...parts].sort((a, b) => a.name.localeCompare(b.name));
        this.partOptions = this.spareParts.slice(0, 50);
      });

    this.sparePartService.getCategoryCatalog()
      .pipe(takeUntil(this.destroy$))
      .subscribe(catalog => this.categories = catalog);
  }

  // ── Repuesto (reporte por producto) ─────────────────────────────────────

  get visibleColumns(): string[] {
    return this.selectedPart
      ? ['plate', 'vehicle', 'type', 'plannedDate', 'status', 'partQty', 'totalCost', 'notes']
      : this.reportColumns;
  }

  partDisplay = (value: SparePart | string | null): string =>
    !value ? '' : typeof value === 'string' ? value : `${value.sku} · ${value.name}`;

  label(code: string): string {
    return categoryLabel(code);
  }

  onPartSearch(): void {
    if (typeof this.partSearch !== 'string') return;
    if (this.selectedPart) this.selectedPart = null;
    const term = this.partSearch.toLowerCase();
    const key = brandKey(this.partSearch);
    this.partOptions = this.spareParts.filter(p =>
      !term ||
      p.sku.toLowerCase().includes(term) ||
      p.name.toLowerCase().includes(term) ||
      (!!key && brandKey(p.brand).includes(key))
    ).slice(0, 50);
  }

  selectPart(part: SparePart): void {
    this.selectedPart = part;
    this.partSearch = part;
    if (this.reportData.length) this.generateReport();
  }

  clearPart(): void {
    this.selectedPart = null;
    this.partSearch = '';
    this.partOptions = this.spareParts.slice(0, 50);
    if (this.reportData.length) this.generateReport();
  }

  /** Cantidad del repuesto seleccionado en una orden (registros antiguos cuentan 1) */
  quantityOf(record: MaintenanceRecord): number {
    if (!this.selectedPart) return 0;
    const id = this.selectedPart.id;
    if (record.parts?.length) {
      return record.parts.filter(p => p.sparePartId === id).reduce((sum, p) => sum + (p.quantity || 1), 0);
    }
    return (record.sparePartIds ?? []).filter(partId => partId === id).length;
  }

  private matchesPeriodAndVehicle(r: MaintenanceRecord): boolean {
    const date = r.completedDate || r.plannedDate;
    return (!this.filterFrom || date >= this.filterFrom) &&
      (!this.filterTo || date <= this.filterTo) &&
      (!this.filterVehicle || r.vehicleId === this.filterVehicle) &&
      r.status !== 'CANCELLED';
  }

  get partUnits(): number {
    return this.allRecords.filter(r => this.matchesPeriodAndVehicle(r)).reduce((sum, r) => sum + this.quantityOf(r), 0);
  }

  get partOrders(): number {
    return this.allRecords.filter(r => this.matchesPeriodAndVehicle(r) && this.quantityOf(r) > 0).length;
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  generateReport(): void {
    this.loading = true;
    this.reportData = this.allRecords.filter(r => {
      const inDateRange =
        (!this.filterFrom || r.plannedDate >= this.filterFrom) &&
        (!this.filterTo   || r.plannedDate <= this.filterTo);
      const matchVehicle = !this.filterVehicle || r.vehicleId === this.filterVehicle;
      const matchType    = !this.filterType    || r.type === this.filterType;
      const matchPart    = !this.selectedPart  || this.quantityOf(r) > 0;
      return inDateRange && matchVehicle && matchType && matchPart;
    });
    this.loading = false;
  }

  clearFilters(): void {
    this.filterFrom = '';
    this.filterTo = '';
    this.filterVehicle = '';
    this.filterType = '';
    this.filterCategory = '';
    this.clearPart();
    this.reportData = [];
  }

  get totalCost(): number {
    return this.reportData.reduce((sum, r) => sum + r.totalCost, 0);
  }

  statusLabel(status: string): string {
    const map: Record<string, string> = {
      PLANNED: 'Planificado',
      IN_PROGRESS: 'En Progreso',
      COMPLETED: 'Completado',
      OVERDUE: 'Vencido',
      CANCELLED: 'Cancelado'
    };
    return map[status] ?? status;
  }

  vehicleFor(vehicleId: string): Vehicle | undefined {
    return this.vehiclesById.get(vehicleId);
  }

  vehiclePlate(vehicleId: string): string {
    return this.vehicleFor(vehicleId)?.plate ?? 'No disponible';
  }

  vehicleLabel(vehicleId: string): string {
    const vehicle = this.vehicleFor(vehicleId);
    return vehicle ? `${vehicle.brand} ${vehicle.model} ${vehicle.year}` : 'No disponible';
  }

  exportCSV(): void {
    if (!this.reportData.length) return;
    const header = 'patente,vehiculo,tipo,fechaPlanificada,estado,costoTotal,notas';
    const rows = this.reportData.map(r => [
      this.vehiclePlate(r.vehicleId),
      this.vehicleLabel(r.vehicleId),
      r.type,
      r.plannedDate,
      r.status,
      r.totalCost,
      r.notes
    ].map(value => this.csvValue(value)).join(','));
    const csv = [header, ...rows].join('\n');
    const blob = new Blob([csv], { type: 'text/csv' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `reporte-mantenimiento-${Date.now()}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    this.snackBar.open('CSV exportado', 'Cerrar', { duration: 2000 });
  }

  exportPDF(): void {
    this.download('maintenance', 'pdf');
  }

  /** Descarga un reporte generado por el servidor aplicando los filtros actuales */
  download(kind: ReportKind, format: ReportFormat): void {
    if (kind === 'kardex' && !this.selectedPart) {
      this.snackBar.open('Seleccione un repuesto para generar su kardex', 'Cerrar', { duration: 3000 });
      return;
    }
    this.downloading = true;
    this.reportService.download(kind, format, {
      from: this.filterFrom || undefined,
      to: this.filterTo || undefined,
      vehicleId: ['kpis', 'kardex', 'inventory', 'consumption'].includes(kind) ? undefined : (this.filterVehicle || undefined),
      maintenanceType: kind === 'maintenance' ? (this.filterType || undefined) : undefined,
      sparePartId: ['kpis', 'model', 'inventory', 'consumption'].includes(kind) ? undefined : (this.selectedPart?.id || undefined),
      category: (kind === 'parts' && !this.selectedPart) || kind === 'inventory' ? (this.filterCategory || undefined) : undefined
    }).subscribe({
      next: () => {
        this.downloading = false;
        this.snackBar.open('Reporte descargado', 'Cerrar', { duration: 2000 });
      },
      error: err => {
        this.downloading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo generar el reporte'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  private csvValue(value: string | number | null | undefined): string {
    const text = String(value ?? '');
    return `"${text.replace(/"/g, '""')}"`;
  }
}
