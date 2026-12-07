import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatChipsModule } from '@angular/material/chips';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatTooltipModule } from '@angular/material/tooltip';

import { SparePartService } from '../../../core/services/spare-part.service';
import { PART_CATEGORIES, PartCategoryOption, SparePart, categoryLabel } from '../../../core/models/spare-part.model';
import { PermissionService } from '../../../core/services/permission.service';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { LoadingSpinnerComponent } from '../../../shared/components/loading-spinner.component';
import { EmptyStateComponent } from '../../../shared/components/empty-state.component';
import { ConfirmationDialogComponent } from '../../../shared/components/confirmation-dialog.component';
import { PartsFormComponent } from './parts-form.component';
import { StockMovementComponent } from './stock-movement.component';
import { BrandsDialogComponent } from './brands-dialog.component';
import { KardexDialogComponent } from './kardex-dialog.component';

import { RouterModule } from '@angular/router';
import { PartPlanning, STOCK_STATUS, StockStatus } from '../../../core/models/inventory.model';
import { InventoryService } from '../../../core/services/inventory.service';

@Component({
  selector: 'app-parts-list',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatChipsModule,
    MatMenuModule,
    MatSnackBarModule,
    MatDialogModule,
    MatTooltipModule,
    MatSlideToggleModule,
    RouterModule,
    LoadingSpinnerComponent,
    EmptyStateComponent
  ],
  template: `
    <div class="space-y-6">

      <div class="flex justify-between items-center">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Inventario de Repuestos</h1>
          <p class="text-gray-600">Controle los niveles de stock y gestione los repuestos</p>
        </div>
        <div class="flex gap-2">
          <button mat-stroked-button routerLink="/inventory">
            <mat-icon>traffic</mat-icon> Planificación EOQ
          </button>
          <button mat-stroked-button (click)="onMovements()">
            <mat-icon>receipt_long</mat-icon> Movimientos
          </button>
          <button mat-stroked-button (click)="onBrands()">
            <mat-icon>sell</mat-icon> Marcas
          </button>
          <button mat-raised-button color="primary" (click)="onAdd()" *ngIf="canManage">
            <mat-icon>add</mat-icon> Agregar Repuesto
          </button>
        </div>
      </div>

      <mat-card>
        <mat-card-content class="p-4 space-y-3">
          <div class="grid grid-cols-1 md:grid-cols-4 gap-4 items-start">
            <mat-form-field class="w-full md:col-span-2" subscriptSizing="dynamic">
              <mat-label>Buscar repuestos</mat-label>
              <input matInput [(ngModel)]="searchTerm" (ngModelChange)="applyFilter()" placeholder="Nombre, SKU o marca…" />
              <mat-icon matSuffix>search</mat-icon>
            </mat-form-field>

            <mat-form-field class="w-full" subscriptSizing="dynamic">
              <mat-label>Marca</mat-label>
              <mat-select [(ngModel)]="selectedBrand" (ngModelChange)="loadParts()">
                <mat-option value="">Todas las marcas</mat-option>
                <mat-option *ngFor="let b of brands" [value]="b">{{ b }}</mat-option>
              </mat-select>
            </mat-form-field>

            <div class="flex items-center gap-3 h-14">
              <button mat-stroked-button type="button" (click)="clearFilters()"
                      [disabled]="!searchTerm && !selectedCategories.length && !selectedBrand && !statusFilter">
                <mat-icon>refresh</mat-icon> Limpiar
              </button>
            </div>
          </div>

          <!-- Semaforo de inventario -->
          <div>
            <p class="text-xs font-semibold text-gray-500 uppercase mb-1">Semáforo de reposición</p>
            <div class="flex flex-wrap gap-2">
              <button type="button" *ngFor="let st of statusOrder" (click)="toggleStatus(st)"
                      class="flex items-center gap-2 rounded-full border px-3 py-1 text-sm transition"
                      [ngClass]="statusFilter === st ? 'border-gray-800 shadow-sm' : 'border-gray-200 hover:border-gray-400'"
                      [matTooltip]="statusInfo[st].help">
                <span class="inline-block h-3 w-3 rounded-full" [ngClass]="statusInfo[st].dot"></span>
                {{ statusInfo[st].label }}
                <span class="font-semibold">{{ statusCounts[st] }}</span>
              </button>
            </div>
          </div>

          <div>
            <p class="text-xs font-semibold text-gray-500 uppercase mb-1">Categorías</p>
            <mat-chip-listbox multiple [(ngModel)]="selectedCategories" (ngModelChange)="loadParts()" aria-label="Filtrar por categoría">
              <mat-chip-option *ngFor="let c of categoryOptions" [value]="c.code">
                {{ c.label }}<span class="ml-1 text-xs opacity-70">({{ categoryCounts[c.code] || 0 }})</span>
              </mat-chip-option>
            </mat-chip-listbox>
          </div>
          <p class="text-xs text-gray-500">
            Mostrando {{ filteredParts.length }} de {{ totalParts }} repuestos · valor del inventario mostrado: {{ inventoryValue | currency }}
          </p>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-content class="p-0 relative">
          <app-loading-spinner [loading]="loading" />
          <app-empty-state
            *ngIf="!loading && filteredParts.length === 0"
            icon="inventory_2"
            message="No se encontraron repuestos."
            subMessage="Agregue un repuesto o ajuste la búsqueda." />

          <table mat-table [dataSource]="filteredParts" class="w-full" *ngIf="filteredParts.length">

            <ng-container matColumnDef="sku">
              <th mat-header-cell *matHeaderCellDef>SKU</th>
              <td mat-cell *matCellDef="let p" class="font-mono text-sm">{{ p.sku }}</td>
            </ng-container>

            <ng-container matColumnDef="name">
              <th mat-header-cell *matHeaderCellDef>Nombre</th>
              <td mat-cell *matCellDef="let p">
                <div class="font-medium">{{ p.name }}</div>
              </td>
            </ng-container>

            <ng-container matColumnDef="brand">
              <th mat-header-cell *matHeaderCellDef>Marca</th>
              <td mat-cell *matCellDef="let p">
                <span *ngIf="p.brand; else noBrand">{{ p.brand }}</span>
                <ng-template #noBrand><span class="text-xs text-orange-600" matTooltip="Edite el repuesto para asignar una marca del catálogo">Sin marca</span></ng-template>
              </td>
            </ng-container>

            <ng-container matColumnDef="category">
              <th mat-header-cell *matHeaderCellDef>Categoría</th>
              <td mat-cell *matCellDef="let p">
                <span class="text-xs px-2 py-1 rounded-full bg-gray-100 text-gray-700">{{ label(p.category) }}</span>
              </td>
            </ng-container>

            <ng-container matColumnDef="semaphore">
              <th mat-header-cell *matHeaderCellDef>Semáforo</th>
              <td mat-cell *matCellDef="let p">
                <ng-container *ngIf="planning[p.id] as plan">
                  <span class="inline-flex items-center gap-2 text-xs px-2 py-1 rounded-full cursor-help"
                        [ngClass]="statusInfo[plan.status].chip" [matTooltip]="planTooltip(plan)">
                    <span class="inline-block h-2.5 w-2.5 rounded-full" [ngClass]="statusInfo[plan.status].dot"></span>
                    {{ plan.statusLabel }}
                  </span>
                </ng-container>
              </td>
            </ng-container>

            <ng-container matColumnDef="stock">
              <th mat-header-cell *matHeaderCellDef>Stock</th>
              <td mat-cell *matCellDef="let p">
                <span class="font-semibold" [ngClass]="stockText(p)">{{ p.stock }}</span>
                <span *ngIf="planning[p.id] as plan" class="block text-xs text-gray-500">
                  ROP {{ plan.reorderPoint }}{{ plan.eoq ? ' · EOQ ' + plan.eoq : '' }}
                </span>
              </td>
            </ng-container>

            <ng-container matColumnDef="minStock">
              <th mat-header-cell *matHeaderCellDef>Stock Mín.</th>
              <td mat-cell *matCellDef="let p">{{ p.minStock }}</td>
            </ng-container>

            <ng-container matColumnDef="unitCost">
              <th mat-header-cell *matHeaderCellDef>Costo Unitario</th>
              <td mat-cell *matCellDef="let p">{{ p.unitCost | currency }}</td>
            </ng-container>

            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef>Acciones</th>
              <td mat-cell *matCellDef="let p">
                <button mat-icon-button matTooltip="Ver kardex" (click)="onKardex(p)">
                  <mat-icon>receipt_long</mat-icon>
                </button>
                <button mat-icon-button [matMenuTriggerFor]="rowMenu" (click)="activePart = p" *ngIf="canManage">
                  <mat-icon>more_vert</mat-icon>
                </button>
              </td>
            </ng-container>

            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"
                [ngClass]="rowClass(row)">
            </tr>
          </table>

          <mat-menu #rowMenu="matMenu">
            <button mat-menu-item (click)="onKardex(activePart!, true)">
              <mat-icon>add_shopping_cart</mat-icon><span>Registrar compra / movimiento</span>
            </button>
            <button mat-menu-item (click)="onAdjustStock(activePart!)">
              <mat-icon>swap_vert</mat-icon><span>Ajuste rápido de stock</span>
            </button>
            <button mat-menu-item (click)="onEdit(activePart!)">
              <mat-icon>edit</mat-icon><span>Editar</span>
            </button>
            <button mat-menu-item (click)="onDelete(activePart!)" *ngIf="canDelete">
              <mat-icon>delete</mat-icon><span>Eliminar</span>
            </button>
          </mat-menu>
        </mat-card-content>
      </mat-card>
    </div>
  `
})
export class PartsListComponent implements OnInit, OnDestroy {
  parts: SparePart[] = [];
  filteredParts: SparePart[] = [];
  loading = false;
  searchTerm = '';
  activePart: SparePart | null = null;
  columns = ['semaphore', 'sku', 'name', 'brand', 'category', 'stock', 'minStock', 'unitCost', 'actions'];
  planning: Record<string, PartPlanning> = {};
  statusInfo = STOCK_STATUS;
  statusOrder: StockStatus[] = ['RED', 'YELLOW', 'GREEN'];
  statusFilter: StockStatus | '' = '';
  statusCounts: Record<StockStatus, number> = { RED: 0, YELLOW: 0, GREEN: 0 };
  categoryOptions: PartCategoryOption[] = PART_CATEGORIES;
  selectedCategories: string[] = [];
  categoryCounts: Record<string, number> = {};
  brands: string[] = [];
  selectedBrand = '';
  totalParts = 0;
  inventoryValue = 0;
  canManage = false;
  canDelete = false;

  private destroy$ = new Subject<void>();

  constructor(
    private sparePartService: SparePartService,
    private inventoryService: InventoryService,
    private dialog: MatDialog,
    private snackBar: MatSnackBar,
    private permissions: PermissionService
  ) {}

  ngOnInit(): void {
    this.canManage = this.permissions.canManage();
    this.canDelete = this.permissions.canDelete();
    this.loadCategories();
    this.loadBrands();
    this.loadParts();
  }

  label(code: string): string {
    return categoryLabel(code);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /** Semaforo y EOQ de todos los repuestos */
  loadPlanning(): void {
    this.inventoryService.getPlanning().pipe(takeUntil(this.destroy$)).subscribe({
      next: (list: PartPlanning[]) => {
        this.planning = Object.fromEntries(list.map(p => [p.sparePartId, p]));
        this.statusCounts = { RED: 0, YELLOW: 0, GREEN: 0 };
        list.forEach(p => this.statusCounts[p.status]++);
        this.applyFilter();
      },
      error: () => this.planning = {}
    });
  }

  toggleStatus(status: StockStatus): void {
    this.statusFilter = this.statusFilter === status ? '' : status;
    this.applyFilter();
  }

  planTooltip(plan: PartPlanning): string {
    const parts = [plan.recommendation, `Punto de reorden: ${plan.reorderPoint} u.`];
    if (plan.eoq) parts.push(`Lote económico (EOQ): ${plan.eoq} u.`);
    if (plan.coverageDays != null) parts.push(`Cobertura: ${Math.round(plan.coverageDays)} días`);
    parts.push(`Entrega del proveedor: ${plan.leadTimeDays} días`);
    return parts.join(' · ');
  }

  stockText(part: SparePart): string {
    const status = this.planning[part.id]?.status;
    return status === 'RED' ? 'text-red-600' : status === 'YELLOW' ? 'text-amber-600' : 'text-gray-900';
  }

  rowClass(part: SparePart): string {
    const status = this.planning[part.id]?.status;
    return status === 'RED' ? 'bg-red-50' : status === 'YELLOW' ? 'bg-amber-50' : '';
  }

  loadParts(): void {
    this.loadPlanning();
    this.loading = true;
    this.sparePartService.getAll(this.selectedCategories, this.selectedBrand)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: data => {
          this.parts = data;
          this.applyFilter();
          this.loading = false;
        },
        error: () => {
          this.loading = false;
          this.snackBar.open('Error al cargar los repuestos', 'Cerrar', { duration: 3000 });
        }
      });
  }

  /** Catálogo de categorías + conteo de repuestos por categoría (sobre todo el inventario) */
  loadCategories(): void {
    this.sparePartService.getCategoryCatalog()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: catalog => {
          this.sparePartService.getAll()
            .pipe(takeUntil(this.destroy$))
            .subscribe(all => {
              this.totalParts = all.length;
              this.categoryCounts = all.reduce<Record<string, number>>((acc, p) => {
                acc[p.category] = (acc[p.category] || 0) + 1;
                return acc;
              }, {});
              // Categorías antiguas fuera del catálogo también se pueden filtrar
              const extra = Object.keys(this.categoryCounts)
                .filter(code => !catalog.some(c => c.code === code))
                .map(code => ({ code, label: `${code} (sin estandarizar)` }));
              this.categoryOptions = [...catalog, ...extra];
            });
        },
        error: () => this.snackBar.open('Error al cargar las categorías', 'Cerrar', { duration: 3000 })
      });
  }

  loadBrands(): void {
    this.sparePartService.getUsedBrands()
      .pipe(takeUntil(this.destroy$))
      .subscribe(brands => this.brands = brands);
  }

  onBrands(): void {
    this.dialog.open(BrandsDialogComponent, { width: '560px' }).afterClosed().subscribe(() => {
      this.loadBrands();
      this.loadParts();
    });
  }

  applyFilter(): void {
    const term = this.searchTerm.toLowerCase();
    this.filteredParts = this.parts.filter(p =>
      (!term ||
        p.name.toLowerCase().includes(term) ||
        p.sku.toLowerCase().includes(term) ||
        (p.brand ?? '').toLowerCase().includes(term) ||
        categoryLabel(p.category).toLowerCase().includes(term)) &&
      (!this.statusFilter || this.planning[p.id]?.status === this.statusFilter)
    );
    this.inventoryValue = this.filteredParts.reduce((sum, p) => sum + p.stock * p.unitCost, 0);
  }

  clearFilters(): void {
    this.searchTerm = '';
    this.selectedCategories = [];
    this.selectedBrand = '';
    this.statusFilter = '';
    this.loadParts();
  }

  private refreshAll(): void {
    this.loadParts();
    this.loadCategories();
    this.loadBrands();
  }

  onAdd(): void {
    const ref = this.dialog.open(PartsFormComponent, { width: '600px', data: null });
    ref.afterClosed().subscribe((part: Omit<SparePart, 'id'> | null) => {
      if (part) {
        this.sparePartService.create(part)
          .pipe(takeUntil(this.destroy$))
          .subscribe({
            next: () => {
              this.snackBar.open('Repuesto agregado', 'Cerrar', { duration: 2000 });
              this.refreshAll();
            },
            error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo agregar el repuesto'), 'Cerrar', { duration: 4000 })
          });
      }
    });
  }

  onEdit(part: SparePart): void {
    const ref = this.dialog.open(PartsFormComponent, { width: '600px', data: part });
    ref.afterClosed().subscribe((updated: SparePart | null) => {
      if (updated) {
        this.sparePartService.update(part.id, updated)
          .pipe(takeUntil(this.destroy$))
          .subscribe({
            next: () => {
              this.snackBar.open('Repuesto actualizado', 'Cerrar', { duration: 2000 });
              this.refreshAll();
            },
            error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo actualizar el repuesto'), 'Cerrar', { duration: 4000 })
          });
      }
    });
  }

  onAdjustStock(part: SparePart): void {
    const ref = this.dialog.open(StockMovementComponent, { width: '360px', data: part });
    ref.afterClosed().subscribe((delta: number | null) => {
      if (delta !== null && delta !== undefined) {
        this.sparePartService.adjustStock(part.id, delta)
          .pipe(takeUntil(this.destroy$))
          .subscribe({
            next: () => {
              this.snackBar.open('Stock actualizado', 'Cerrar', { duration: 2000 });
              this.refreshAll();
            },
            error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo ajustar el stock'), 'Cerrar', { duration: 4000 })
          });
      }
    });
  }

  /** Kardex valorizado del repuesto (consulta para todos; registro para supervisor y administrador) */
  onKardex(part: SparePart, openForm = false): void {
    const ref = this.dialog.open(KardexDialogComponent, {
      width: '1100px',
      maxWidth: '96vw',
      data: { part, canManage: this.canManage }
    });
    if (openForm && this.canManage) ref.componentInstance.showForm = true;
    ref.afterClosed().subscribe(() => this.refreshAll());
  }

  /** Movimientos de todos los repuestos */
  onMovements(): void {
    import('./movements-dialog.component').then(m => this.dialog.open(m.MovementsDialogComponent, {
      width: '1100px',
      maxWidth: '96vw'
    }));
  }

  onDelete(part: SparePart): void {
    const ref = this.dialog.open(ConfirmationDialogComponent, {
      data: {
        title: 'Eliminar Repuesto',
        message: `¿Eliminar "${part.name}" (${part.sku})?`,
        confirmLabel: 'Eliminar'
      }
    });
    ref.afterClosed().subscribe((confirmed: boolean) => {
      if (confirmed) {
        this.sparePartService.delete(part.id)
          .pipe(takeUntil(this.destroy$))
          .subscribe({
            next: () => {
              this.snackBar.open('Repuesto eliminado', 'Cerrar', { duration: 2000 });
              this.refreshAll();
            },
            error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo eliminar el repuesto'), 'Cerrar', { duration: 4000 })
          });
      }
    });
  }
}
