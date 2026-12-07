import { Component, ElementRef, NgZone, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { Chart, registerables } from 'chart.js';

import {
  ConsumptionAnalysis, InventorySettings, PartConsumption, PartPlanning, STOCK_STATUS, StockStatus
} from '../../../core/models/inventory.model';
import { categoryLabel } from '../../../core/models/spare-part.model';
import { InventoryService } from '../../../core/services/inventory.service';
import { PermissionService } from '../../../core/services/permission.service';
import { ReportFormat, ReportKind, ReportService } from '../../../core/services/report.service';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { addDays, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

/**
 * Planificación de inventario: EOQ clásico con reposición instantánea, punto de
 * reorden, semáforo y consumo de repuestos de los vehículos más recurrentes.
 */
@Component({
  selector: 'app-inventory-planning',
  standalone: true,
  imports: [
    CommonModule, FormsModule, RouterModule, MatCardModule, MatTabsModule, MatTableModule, MatButtonModule,
    MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatTooltipModule, MatSnackBarModule,
    MatProgressBarModule, DateRangeFilterComponent
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap justify-between items-start gap-3">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Planificación de Inventario</h1>
          <p class="text-gray-600 max-w-3xl">
            Lote económico de pedido (EOQ clásico, reposición inmediata), punto de reorden, semáforo de reposición y
            consumo de repuestos de los vehículos más recurrentes.
          </p>
        </div>
        <button mat-stroked-button routerLink="/spare-parts"><mat-icon>inventory_2</mat-icon> Inventario</button>
      </div>

      <mat-tab-group (selectedIndexChange)="onTab($event)" animationDuration="0ms">
        <!-- ============================== EOQ y semaforo -->
        <mat-tab label="EOQ y semáforo">
          <div class="space-y-6 pt-4">
            <div class="grid grid-cols-1 md:grid-cols-4 gap-4">
              <button type="button" *ngFor="let st of statusOrder" (click)="toggleStatus(st)"
                      class="text-left rounded-xl border p-4 transition"
                      [ngClass]="statusFilter === st ? 'border-gray-800 shadow' : 'border-gray-200 hover:border-gray-400'">
                <div class="flex items-center gap-2">
                  <span class="inline-block h-4 w-4 rounded-full" [ngClass]="statusInfo[st].dot"></span>
                  <span class="font-semibold">{{ statusInfo[st].label }}</span>
                </div>
                <p class="text-3xl font-bold mt-2">{{ counts[st] }}</p>
                <p class="text-xs text-gray-500">{{ statusInfo[st].help }}</p>
              </button>
              <div class="rounded-xl border border-gray-200 p-4">
                <p class="font-semibold flex items-center gap-1"><mat-icon class="!text-base">shopping_cart</mat-icon> Pedido sugerido</p>
                <p class="text-3xl font-bold mt-2">{{ orderValue | currency }}</p>
                <p class="text-xs text-gray-500">{{ toOrder }} repuestos en rojo · lote EOQ al costo promedio</p>
              </div>
            </div>

            <!-- Formulas -->
            <div class="rounded-lg border border-primary-100 bg-primary-50 p-4 text-sm text-primary-900 space-y-1">
              <p class="font-semibold flex items-center gap-1"><mat-icon class="!text-base">functions</mat-icon> Modelo EOQ clásico (reposición inmediata)</p>
              <p><b>Q* = √(2·D·S / H)</b> lote económico · <b>D</b> demanda anual = consumo diario <b>d</b> × 365 ·
                <b>S</b> costo por pedido · <b>H = i·C</b> costo anual de mantener una unidad.</p>
              <p><b>ROP = d·L + SS</b> punto de reorden (nunca menor que el stock mínimo) · <b>SS = z·σd·√L</b> stock de seguridad ·
                <b>L</b> tiempo de entrega.</p>
              <p>Semáforo: <b class="text-red-700">rojo</b> stock ≤ ROP (pedir ya) ·
                <b class="text-amber-700">amarillo</b> stock ≤ ROP + d·L (llegará al punto de reorden en un tiempo de entrega) ·
                <b class="text-green-700">verde</b> por encima. Sin consumo registrado se usa el stock mínimo.</p>
            </div>

            <!-- Parametros -->
            <mat-card *ngIf="settings">
              <mat-card-header>
                <mat-card-title>Parámetros del modelo</mat-card-title>
                <mat-card-subtitle>{{ isAdmin ? 'Solo el administrador puede modificarlos' : 'Solo lectura' }}</mat-card-subtitle>
              </mat-card-header>
              <mat-card-content class="p-4 grid grid-cols-2 md:grid-cols-6 gap-3 items-start">
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>S: costo por pedido</mat-label>
                  <span matTextPrefix>$&nbsp;</span>
                  <input matInput type="number" min="0.01" step="0.5" [(ngModel)]="settings.orderCost" [disabled]="!isAdmin" />
                </mat-form-field>
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>i: costo de mantener (%/año)</mat-label>
                  <input matInput type="number" min="1" max="100" [ngModel]="holdingPct" (ngModelChange)="holdingPct = $event"
                         [disabled]="!isAdmin" />
                  <span matTextSuffix>%</span>
                </mat-form-field>
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>L general (días)</mat-label>
                  <input matInput type="number" min="0" [(ngModel)]="settings.defaultLeadTimeDays" [disabled]="!isAdmin" />
                </mat-form-field>
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>Nivel de servicio</mat-label>
                  <mat-select [(ngModel)]="settings.serviceLevel" [disabled]="!isAdmin">
                    <mat-option [value]="0.9">90 % (z = 1,28)</mat-option>
                    <mat-option [value]="0.95">95 % (z = 1,65)</mat-option>
                    <mat-option [value]="0.975">97,5 % (z = 1,96)</mat-option>
                    <mat-option [value]="0.99">99 % (z = 2,33)</mat-option>
                  </mat-select>
                </mat-form-field>
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>Historial (días)</mat-label>
                  <input matInput type="number" min="30" max="1095" [(ngModel)]="settings.analysisDays" [disabled]="!isAdmin" />
                </mat-form-field>
                <div class="flex gap-2 pt-1" *ngIf="isAdmin">
                  <button mat-raised-button color="primary" (click)="saveSettings()" [disabled]="saving">
                    <mat-icon>save</mat-icon> Recalcular
                  </button>
                </div>
              </mat-card-content>
            </mat-card>

            <mat-card>
              <mat-card-header class="flex justify-between">
                <mat-card-title>Repuestos ({{ visiblePlans.length }})</mat-card-title>
              </mat-card-header>
              <div class="flex flex-wrap gap-2 px-4 pt-2">
                <button mat-stroked-button (click)="download('inventory', 'pdf')" [disabled]="downloading"><mat-icon>picture_as_pdf</mat-icon> PDF</button>
                <button mat-stroked-button (click)="download('inventory', 'xlsx')" [disabled]="downloading"><mat-icon>table_view</mat-icon> Excel</button>
              </div>
              <mat-progress-bar *ngIf="loadingPlans" mode="indeterminate"></mat-progress-bar>
              <div class="overflow-x-auto">
                <table mat-table [dataSource]="visiblePlans" class="w-full text-sm">
                  <ng-container matColumnDef="status">
                    <th mat-header-cell *matHeaderCellDef>Semáforo</th>
                    <td mat-cell *matCellDef="let p">
                      <span class="inline-flex items-center gap-2 text-xs px-2 py-1 rounded-full whitespace-nowrap" [ngClass]="statusDetails(p.status).chip">
                        <span class="inline-block h-2.5 w-2.5 rounded-full" [ngClass]="statusDetails(p.status).dot"></span>{{ p.statusLabel }}
                      </span>
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="part">
                    <th mat-header-cell *matHeaderCellDef>Repuesto</th>
                    <td mat-cell *matCellDef="let p">
                      <div class="font-medium">{{ p.name }}</div>
                      <div class="text-xs text-gray-500"><span class="font-mono">{{ p.sku }}</span> · {{ category(p.category) }}</div>
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="stock">
                    <th mat-header-cell *matHeaderCellDef class="!text-right">Stock</th>
                    <td mat-cell *matCellDef="let p" class="text-right font-semibold">{{ p.stock }}</td>
                  </ng-container>
                  <ng-container matColumnDef="demand">
                    <th mat-header-cell *matHeaderCellDef class="!text-right" matTooltip="d = demanda diaria; D = demanda anual">d / D</th>
                    <td mat-cell *matCellDef="let p" class="text-right whitespace-nowrap">
                      <ng-container *ngIf="p.hasDemand; else noDemand">{{ p.dailyDemand | number:'1.2-2' }} / {{ p.annualDemand | number:'1.0-0' }}</ng-container>
                      <ng-template #noDemand><span class="text-gray-400">sin consumo</span></ng-template>
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="eoq">
                    <th mat-header-cell *matHeaderCellDef class="!text-right">EOQ</th>
                    <td mat-cell *matCellDef="let p" class="text-right font-semibold"
                        [matTooltip]="p.eoq ? 'Pedidos al año: ' + (p.ordersPerYear | number:'1.1-1') + ' · cada ' + (p.cycleDays | number:'1.0-0') + ' días' : ''">
                      {{ p.eoq ?? '—' }}
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="ss">
                    <th mat-header-cell *matHeaderCellDef class="!text-right" matTooltip="Stock de seguridad">SS</th>
                    <td mat-cell *matCellDef="let p" class="text-right">{{ p.safetyStock }}</td>
                  </ng-container>
                  <ng-container matColumnDef="rop">
                    <th mat-header-cell *matHeaderCellDef class="!text-right" matTooltip="Punto de reorden">ROP</th>
                    <td mat-cell *matCellDef="let p" class="text-right">{{ p.reorderPoint }}</td>
                  </ng-container>
                  <ng-container matColumnDef="lead">
                    <th mat-header-cell *matHeaderCellDef class="!text-right" matTooltip="Tiempo de entrega del proveedor">L</th>
                    <td mat-cell *matCellDef="let p" class="text-right">{{ p.leadTimeDays }} d</td>
                  </ng-container>
                  <ng-container matColumnDef="coverage">
                    <th mat-header-cell *matHeaderCellDef class="!text-right">Cobertura</th>
                    <td mat-cell *matCellDef="let p" class="text-right whitespace-nowrap">
                      {{ p.coverageDays != null ? (p.coverageDays | number:'1.0-0') + ' días' : '—' }}
                      <div class="text-xs text-gray-500" *ngIf="p.reorderDate && p.status === 'GREEN'">pedir el {{ p.reorderDate | date:'dd/MM' }}</div>
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="order">
                    <th mat-header-cell *matHeaderCellDef class="!text-right">Pedir</th>
                    <td mat-cell *matCellDef="let p" class="text-right">
                      <span [class.font-bold]="p.status !== 'GREEN'">{{ p.status === 'GREEN' ? '—' : p.suggestedOrder + ' u.' }}</span>
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="cost">
                    <th mat-header-cell *matHeaderCellDef class="!text-right" matTooltip="Costo anual = pedidos + mantener inventario">Costo anual</th>
                    <td mat-cell *matCellDef="let p" class="text-right whitespace-nowrap"
                        [matTooltip]="p.annualTotalCost != null ? 'Pedidos ' + (p.annualOrderingCost | currency) + ' + mantener ' + (p.annualHoldingCost | currency) : ''">
                      {{ p.annualTotalCost != null ? (p.annualTotalCost | currency) : '—' }}
                    </td>
                  </ng-container>
                  <ng-container matColumnDef="recommendation">
                    <th mat-header-cell *matHeaderCellDef>Recomendación</th>
                    <td mat-cell *matCellDef="let p" class="text-xs text-gray-700 min-w-[220px]">{{ p.recommendation }}</td>
                  </ng-container>
                  <tr mat-header-row *matHeaderRowDef="planColumns"></tr>
                  <tr mat-row *matRowDef="let row; columns: planColumns;"
                      [ngClass]="row.status === 'RED' ? 'bg-red-50' : row.status === 'YELLOW' ? 'bg-amber-50' : ''"></tr>
                </table>
                <p *ngIf="!loadingPlans && !visiblePlans.length" class="text-center text-gray-500 py-6">Sin repuestos.</p>
              </div>
            </mat-card>
          </div>
        </mat-tab>

        <!-- ============================== Consumo por vehiculos recurrentes -->
        <mat-tab label="Consumo por vehículos recurrentes">
          <div class="space-y-6 pt-4">
            <mat-card>
              <mat-card-content class="p-4 grid grid-cols-1 md:grid-cols-4 gap-3 items-start">
                <app-date-range-filter class="md:col-span-2" [from]="from" [to]="to" [max]="today" [compact]="true"
                                       (rangeChange)="onRange($event)" />
                <mat-form-field subscriptSizing="dynamic">
                  <mat-label>Vehículos recurrentes</mat-label>
                  <mat-select [(ngModel)]="top" (ngModelChange)="loadConsumption()">
                    <mat-option *ngFor="let n of [3, 5, 10, 20]" [value]="n">Los {{ n }} con más órdenes</mat-option>
                  </mat-select>
                </mat-form-field>
                <div class="flex gap-2 pt-1">
                  <button mat-stroked-button (click)="download('consumption', 'pdf')" [disabled]="downloading"><mat-icon>picture_as_pdf</mat-icon> PDF</button>
                  <button mat-stroked-button (click)="download('consumption', 'xlsx')" [disabled]="downloading"><mat-icon>table_view</mat-icon> Excel</button>
                </div>
              </mat-card-content>
              <mat-progress-bar *ngIf="loadingConsumption" mode="indeterminate"></mat-progress-bar>
            </mat-card>

            <ng-container *ngIf="consumption as c">
              <div class="grid grid-cols-2 md:grid-cols-4 gap-4">
                <mat-card class="p-4">
                  <p class="text-xs text-gray-500 uppercase">Órdenes del periodo</p>
                  <p class="text-2xl font-bold">{{ c.totalOrders }}</p>
                </mat-card>
                <mat-card class="p-4">
                  <p class="text-xs text-gray-500 uppercase">De los {{ c.topVehicles }} recurrentes</p>
                  <p class="text-2xl font-bold text-primary-700">{{ c.recurrentOrders }}</p>
                  <p class="text-xs text-gray-500">{{ c.recurrentOrdersShare | number:'1.0-1' }} % de las órdenes</p>
                </mat-card>
                <mat-card class="p-4" *ngFor="let a of c.abc">
                  <p class="text-xs text-gray-500 uppercase">Clase {{ a.abcClass }}</p>
                  <p class="text-2xl font-bold" [ngClass]="abcText(a.abcClass)">{{ a.parts }} repuestos</p>
                  <p class="text-xs text-gray-500">{{ a.valueShare | number:'1.0-1' }} % del valor consumido</p>
                </mat-card>
              </div>

              <div class="grid grid-cols-1 xl:grid-cols-2 gap-6">
                <mat-card>
                  <mat-card-header>
                    <mat-card-title>Vehículos más recurrentes</mat-card-title>
                    <mat-card-subtitle>Ordenados por cantidad de órdenes en el periodo</mat-card-subtitle>
                  </mat-card-header>
                  <div class="overflow-x-auto">
                    <table mat-table [dataSource]="c.vehicles" class="w-full text-sm">
                      <ng-container matColumnDef="rank">
                        <th mat-header-cell *matHeaderCellDef>#</th>
                        <td mat-cell *matCellDef="let v">{{ v.rank }}</td>
                      </ng-container>
                      <ng-container matColumnDef="vehicle">
                        <th mat-header-cell *matHeaderCellDef>Vehículo</th>
                        <td mat-cell *matCellDef="let v">
                          <a [routerLink]="['/vehicles', v.vehicleId]" class="font-mono text-primary-700 hover:underline">{{ v.plate }}</a>
                          <span class="text-gray-500"> {{ v.vehicleLabel }}</span>
                          <div class="text-xs text-gray-500" *ngIf="v.owner">{{ v.owner }}</div>
                        </td>
                      </ng-container>
                      <ng-container matColumnDef="orders">
                        <th mat-header-cell *matHeaderCellDef class="!text-right">Órdenes</th>
                        <td mat-cell *matCellDef="let v" class="text-right font-semibold"
                            [matTooltip]="v.preventive + ' preventivas/predictivas, ' + v.corrective + ' correctivas'">{{ v.orders }}</td>
                      </ng-container>
                      <ng-container matColumnDef="units">
                        <th mat-header-cell *matHeaderCellDef class="!text-right">Repuestos</th>
                        <td mat-cell *matCellDef="let v" class="text-right">{{ v.partsUnits }} u.</td>
                      </ng-container>
                      <ng-container matColumnDef="cost">
                        <th mat-header-cell *matHeaderCellDef class="!text-right">Costo</th>
                        <td mat-cell *matCellDef="let v" class="text-right">{{ v.partsCost | currency }}</td>
                      </ng-container>
                      <tr mat-header-row *matHeaderRowDef="vehicleColumns"></tr>
                      <tr mat-row *matRowDef="let row; columns: vehicleColumns;" [ngClass]="row.recurrent ? 'bg-primary-50' : ''"></tr>
                    </table>
                  </div>
                </mat-card>

                <mat-card>
                  <mat-card-header>
                    <mat-card-title>Entradas vs. salidas</mat-card-title>
                    <mat-card-subtitle>Unidades en el periodo (los 10 repuestos con más movimiento)</mat-card-subtitle>
                  </mat-card-header>
                  <mat-card-content class="p-4">
                    <div class="relative h-80 w-full"><canvas #flowChart></canvas></div>
                  </mat-card-content>
                </mat-card>
              </div>

              <mat-card>
                <mat-card-header>
                  <mat-card-title>Repuestos que más consumen los vehículos recurrentes</mat-card-title>
                  <mat-card-subtitle>Rotación = salidas / stock promedio · ABC por valor de las salidas (A ≈ 80 %, B ≈ 15 %, C ≈ 5 %)</mat-card-subtitle>
                </mat-card-header>
                <div class="overflow-x-auto">
                  <table mat-table [dataSource]="c.parts" class="w-full text-sm">
                    <ng-container matColumnDef="abc">
                      <th mat-header-cell *matHeaderCellDef>ABC</th>
                      <td mat-cell *matCellDef="let p">
                        <span class="inline-flex h-7 w-7 items-center justify-center rounded-full font-bold" [ngClass]="abcChip(p.abcClass)">{{ p.abcClass }}</span>
                      </td>
                    </ng-container>
                    <ng-container matColumnDef="part">
                      <th mat-header-cell *matHeaderCellDef>Repuesto</th>
                      <td mat-cell *matCellDef="let p">
                        <div class="font-medium">{{ p.name }}</div>
                        <div class="text-xs text-gray-500 font-mono">{{ p.sku }}</div>
                      </td>
                    </ng-container>
                    <ng-container matColumnDef="in">
                      <th mat-header-cell *matHeaderCellDef class="!text-right">Entradas</th>
                      <td mat-cell *matCellDef="let p" class="text-right text-green-700">+{{ p.entries }}</td>
                    </ng-container>
                    <ng-container matColumnDef="out">
                      <th mat-header-cell *matHeaderCellDef class="!text-right">Salidas</th>
                      <td mat-cell *matCellDef="let p" class="text-right text-red-700">-{{ p.exits }}
                        <div class="text-xs text-gray-500">{{ p.exitsValue | currency }}</div>
                      </td>
                    </ng-container>
                    <ng-container matColumnDef="recurrent">
                      <th mat-header-cell *matHeaderCellDef>Consumo de recurrentes</th>
                      <td mat-cell *matCellDef="let p" class="min-w-[160px]">
                        <div class="flex items-center gap-2">
                          <div class="h-2 w-24 rounded bg-gray-200 overflow-hidden">
                            <div class="h-2 bg-primary-500" [style.width.%]="p.recurrentShare"></div>
                          </div>
                          <span>{{ p.consumedByRecurrent }} u. ({{ p.recurrentShare | number:'1.0-0' }} %)</span>
                        </div>
                      </td>
                    </ng-container>
                    <ng-container matColumnDef="rotation">
                      <th mat-header-cell *matHeaderCellDef class="!text-right">Rotación</th>
                      <td mat-cell *matCellDef="let p" class="text-right"
                          [matTooltip]="p.daysOfInventory != null ? 'Días de inventario: ' + (p.daysOfInventory | number:'1.0-0') : ''">
                        {{ p.rotation != null ? (p.rotation | number:'1.1-2') : '—' }}
                      </td>
                    </ng-container>
                    <ng-container matColumnDef="vehicles">
                      <th mat-header-cell *matHeaderCellDef>Vehículos que más lo usan</th>
                      <td mat-cell *matCellDef="let p" class="text-xs">{{ p.topVehicles.join(', ') || '—' }}</td>
                    </ng-container>
                    <ng-container matColumnDef="status">
                      <th mat-header-cell *matHeaderCellDef>Semáforo</th>
                      <td mat-cell *matCellDef="let p">
                        <span *ngIf="p.stockStatus" class="inline-flex items-center gap-1 text-xs px-2 py-0.5 rounded-full whitespace-nowrap"
                              [ngClass]="statusDetails(p.stockStatus).chip">
                          <span class="inline-block h-2 w-2 rounded-full" [ngClass]="statusDetails(p.stockStatus).dot"></span>
                          {{ statusDetails(p.stockStatus).label }}
                        </span>
                      </td>
                    </ng-container>
                    <tr mat-header-row *matHeaderRowDef="partColumns"></tr>
                    <tr mat-row *matRowDef="let row; columns: partColumns;"></tr>
                  </table>
                  <p *ngIf="!c.parts.length" class="text-center text-gray-500 py-6">Sin movimientos en el periodo.</p>
                </div>
              </mat-card>
            </ng-container>
          </div>
        </mat-tab>
      </mat-tab-group>
    </div>
  `
})
export class InventoryPlanningComponent implements OnInit, OnDestroy {
  @ViewChild('flowChart') flowChartRef?: ElementRef<HTMLCanvasElement>;

  plans: PartPlanning[] = [];
  visiblePlans: PartPlanning[] = [];
  settings: InventorySettings | null = null;
  holdingPct = 25;
  statusInfo = STOCK_STATUS;
  statusOrder: StockStatus[] = ['RED', 'YELLOW', 'GREEN'];
  statusFilter: StockStatus | '' = '';
  counts: Record<StockStatus, number> = { RED: 0, YELLOW: 0, GREEN: 0 };
  orderValue = 0;
  toOrder = 0;
  loadingPlans = false;
  saving = false;
  downloading = false;
  isAdmin: boolean;
  planColumns = ['status', 'part', 'stock', 'demand', 'eoq', 'ss', 'rop', 'lead', 'coverage', 'order', 'cost', 'recommendation'];

  consumption: ConsumptionAnalysis | null = null;
  loadingConsumption = false;
  top = 10;
  today = startOfToday();
  from = toIsoDate(addDays(startOfToday(), -364));
  to = toIsoDate(startOfToday());
  vehicleColumns = ['rank', 'vehicle', 'orders', 'units', 'cost'];
  partColumns = ['abc', 'part', 'in', 'out', 'recurrent', 'rotation', 'vehicles', 'status'];

  private chart: Chart | null = null;
  private consumptionLoaded = false;

  constructor(
    private inventoryService: InventoryService,
    private reportService: ReportService,
    private snackBar: MatSnackBar,
    private zone: NgZone,
    permissions: PermissionService
  ) {
    this.isAdmin = permissions.isAdmin();
    Chart.register(...registerables);
  }

  ngOnInit(): void {
    this.loadPlans();
    this.inventoryService.getSettings().subscribe({
      next: s => { this.settings = { ...s }; this.holdingPct = Math.round(s.holdingRate * 100); },
      error: () => this.settings = null
    });
  }

  ngOnDestroy(): void {
    this.destroyChart();
  }

  onTab(index: number): void {
    if (index === 1) {
      if (!this.consumptionLoaded) {
        this.loadConsumption();
      } else {
        setTimeout(() => this.renderChart());
      }
    }
  }

  category(code: string): string {
    return categoryLabel(code);
  }

  statusDetails(status: unknown): typeof STOCK_STATUS[StockStatus] {
    if (status === 'RED' || status === 'YELLOW' || status === 'GREEN') {
      return this.statusInfo[status];
    }
    return this.statusInfo.GREEN;
  }

  toggleStatus(status: StockStatus): void {
    this.statusFilter = this.statusFilter === status ? '' : status;
    this.applyFilter();
  }

  loadPlans(): void {
    this.loadingPlans = true;
    this.inventoryService.getPlanning().subscribe({
      next: (list: PartPlanning[]) => {
        this.plans = list;
        this.counts = { RED: 0, YELLOW: 0, GREEN: 0 };
        list.forEach(p => this.counts[p.status]++);
        const red = list.filter(p => p.status === 'RED');
        this.toOrder = red.length;
        this.orderValue = red.reduce((sum, p) => sum + p.suggestedOrder * p.unitCost, 0);
        this.applyFilter();
        this.loadingPlans = false;
      },
      error: err => {
        this.loadingPlans = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo calcular la planificación'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  applyFilter(): void {
    this.visiblePlans = this.plans.filter(p => !this.statusFilter || p.status === this.statusFilter);
  }

  saveSettings(): void {
    if (!this.settings) return;
    this.saving = true;
    this.inventoryService.updateSettings({ ...this.settings, holdingRate: Number(this.holdingPct) / 100 }).subscribe({
      next: s => {
        this.settings = { ...s };
        this.saving = false;
        this.snackBar.open('Parámetros guardados; EOQ recalculado', 'Cerrar', { duration: 2500 });
        this.loadPlans();
        if (this.consumptionLoaded) this.loadConsumption();
      },
      error: err => {
        this.saving = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudieron guardar los parámetros'), 'Cerrar', { duration: 5000 });
      }
    });
  }

  onRange(range: DateRangeValue): void {
    this.from = range.from;
    this.to = range.to;
    this.loadConsumption();
  }

  loadConsumption(): void {
    this.loadingConsumption = true;
    this.inventoryService.getConsumption(this.from, this.to, this.top).subscribe({
      next: c => {
        this.destroyChart();
        this.consumption = c;
        this.consumptionLoaded = true;
        this.loadingConsumption = false;
        setTimeout(() => this.renderChart());
      },
      error: err => {
        this.loadingConsumption = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo analizar el consumo'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  abcChip(cls: string): string {
    return cls === 'A' ? 'bg-red-100 text-red-800' : cls === 'B' ? 'bg-amber-100 text-amber-800' : 'bg-gray-100 text-gray-700';
  }

  abcText(cls: string): string {
    return cls === 'A' ? 'text-red-700' : cls === 'B' ? 'text-amber-700' : 'text-gray-700';
  }

  download(kind: ReportKind, format: ReportFormat): void {
    this.downloading = true;
    const filters = kind === 'consumption' ? { from: this.from, to: this.to } : {};
    this.reportService.download(kind, format, filters).subscribe({
      next: () => this.downloading = false,
      error: err => {
        this.downloading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo generar el reporte'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  /** Chart.js fuera de la zona de Angular para no disparar la detección de cambios al redimensionar. */
  private renderChart(): void {
    const canvas = this.flowChartRef?.nativeElement;
    if (!canvas || !this.consumption) return;
    const top: PartConsumption[] = [...this.consumption.parts]
      .sort((a, b) => (b.entries + b.exits) - (a.entries + a.exits))
      .slice(0, 10);
    this.zone.runOutsideAngular(() => {
      this.destroyChart();
      this.chart = new Chart(canvas, {
        type: 'bar',
        data: {
          labels: top.map(p => p.name.length > 22 ? p.name.slice(0, 21) + '…' : p.name),
          datasets: [
            { label: 'Entradas', data: top.map(p => p.entries), backgroundColor: '#16a34a' },
            { label: 'Salidas', data: top.map(p => p.exits), backgroundColor: '#dc2626' }
          ]
        },
        options: {
          indexAxis: 'y',
          responsive: true,
          maintainAspectRatio: false,
          animation: false,
          plugins: { legend: { position: 'bottom' } },
          scales: { x: { beginAtZero: true, ticks: { precision: 0 } } }
        }
      });
    });
  }

  private destroyChart(): void {
    if (this.chart) {
      this.zone.runOutsideAngular(() => this.chart?.destroy());
      this.chart = null;
    }
  }
}
