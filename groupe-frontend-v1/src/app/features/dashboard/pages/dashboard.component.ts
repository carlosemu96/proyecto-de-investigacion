import { Component, OnInit, AfterViewInit, ElementRef, ViewChild, OnDestroy, NgZone } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { Subject, forkJoin, of } from 'rxjs';
import { catchError, retry, takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatListModule } from '@angular/material/list';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatTooltipModule } from '@angular/material/tooltip';
import { FormsModule } from '@angular/forms';
import { Chart, registerables } from 'chart.js';

import { DashboardService } from '../../../core/services/dashboard.service';
import { AlertService } from '../../../core/services/alert.service';
import { MaintenanceService } from '../../../core/services/maintenance.service';
import { DashboardSummary } from '../../../core/models/dashboard-summary.model';
import { Alert } from '../../../core/models/alert.model';
import { MaintenanceRecord, MAINTENANCE_TYPE_LABELS } from '../../../core/models/maintenance-record.model';
import { PredictionService } from '../../../core/services/prediction.service';
import { VehicleService } from '../../../core/services/vehicle.service';
import { KpiResponse, Prediction, RISK_LABELS, VehicleRisk } from '../../../core/models/prediction.model';
import { Vehicle } from '../../../core/models/vehicle.model';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { addDays, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';
import { InventoryService } from '../../../core/services/inventory.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [
    CommonModule,
    RouterModule,
    MatCardModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatListModule,
    MatChipsModule,
    MatProgressBarModule,
    MatFormFieldModule,
    MatInputModule,
    MatTooltipModule,
    FormsModule,
    DateRangeFilterComponent
  ],
  template: `
    <div class="space-y-6">

      <!-- Encabezado y periodo de los indicadores -->
      <div>
        <h1 class="text-2xl font-bold text-gray-900">Panel de Control</h1>
        <p class="text-gray-600">Estado de la flota, el taller y el inventario</p>
      </div>

      <!-- Tarjetas de estado (siempre visibles: muestran carga, valor o error) -->
      <div class="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        <a *ngFor="let card of statCards" [routerLink]="card.link"
           class="group rounded-xl p-5 text-white shadow-sm transition hover:shadow-md bg-gradient-to-r"
           [ngClass]="card.gradient">
          <div class="flex items-start justify-between gap-3">
            <div class="min-w-0">
              <p class="text-sm font-semibold text-white/85">{{ card.label }}</p>
              <p class="mt-1 h-9 text-3xl font-bold leading-9">
                <span *ngIf="summaryState === 'loading'" class="inline-block h-7 w-14 animate-pulse rounded bg-white/30 align-middle"></span>
                <span *ngIf="summaryState === 'ready'">{{ card.value }}</span>
                <span *ngIf="summaryState === 'error'" class="text-base font-medium">Sin datos</span>
              </p>
              <span class="text-xs text-white/80 underline group-hover:text-white">{{ card.linkLabel }}</span>
            </div>
            <mat-icon class="!h-10 !w-10 !text-[40px] text-white/60">{{ card.icon }}</mat-icon>
          </div>
        </a>
      </div>
      <div *ngIf="summaryState === 'error'" class="flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 px-4 py-2 text-sm text-red-800">
        <mat-icon class="!text-base">cloud_off</mat-icon>
        No se pudieron cargar los totales.
        <button mat-button color="warn" (click)="loadSummaryCards()">Reintentar</button>
      </div>

      <!-- Periodo de los indicadores de confiabilidad -->
      <mat-card>
        <mat-card-content class="!p-4">
          <div class="flex flex-col lg:flex-row lg:items-center gap-4">
            <div class="flex items-center gap-3 lg:min-w-[260px]">
              <div class="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-primary-50 text-primary-600">
                <mat-icon>event</mat-icon>
              </div>
              <div>
                <p class="text-xs font-semibold uppercase text-gray-500">Periodo de los indicadores</p>
                <p class="font-semibold text-gray-900" *ngIf="kpis; else periodLoading">
                  {{ kpis.from | date:'dd/MM/yyyy' }} – {{ kpis.to | date:'dd/MM/yyyy' }}
                  <span class="font-normal text-gray-500">({{ periodDays }} días)</span>
                </p>
                <ng-template #periodLoading><p class="text-gray-400">Cargando…</p></ng-template>
              </div>
            </div>
            <div class="flex flex-wrap gap-2 lg:flex-1">
              <button *ngFor="let p of periodPresets" type="button" (click)="applyPreset(p.days)"
                      class="rounded-full border px-3 py-1 text-sm transition"
                      [ngClass]="activePreset === p.days ? 'border-primary-600 bg-primary-600 text-white' : 'border-gray-300 text-gray-700 hover:border-primary-400 hover:text-primary-700'">
                {{ p.label }}
              </button>
            </div>
            <app-date-range-filter class="w-full lg:w-[340px]" label="Rango personalizado" [compact]="true"
                                   [from]="periodFrom" [to]="periodTo" [max]="today"
                                   (rangeChange)="onPeriodChange($event)" />
          </div>
        </mat-card-content>
      </mat-card>

      <!-- Indicadores de confiabilidad (HU-12) -->
      <div class="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-6">
        <mat-card *ngFor="let k of kpiCards" [matTooltip]="k.hint">
          <mat-card-content class="p-4">
            <div class="flex items-center gap-2 text-gray-500 text-xs font-semibold uppercase">
              <mat-icon [ngClass]="k.color" style="font-size:20px;width:20px;height:20px">{{ k.icon }}</mat-icon>
              {{ k.label }}
            </div>
            <p class="text-2xl font-bold text-gray-900 mt-2">{{ k.value }}</p>
          </mat-card-content>
        </mat-card>
      </div>

      <!-- Fila de gráficos -->
      <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <mat-card>
          <mat-card-header>
            <mat-card-title>Tendencia de Mantenimientos</mat-card-title>
            <mat-card-subtitle>Mantenimientos por mes y tipo en el periodo</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <div class="relative h-64 w-full"><canvas #maintenanceChart></canvas></div>
          </mat-card-content>
        </mat-card>

        <mat-card>
          <mat-card-header>
            <mat-card-title>Distribución por Estado</mat-card-title>
            <mat-card-subtitle>Registros de mantenimiento por estado</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <div class="relative h-64 w-full"><canvas #statusChart></canvas></div>
          </mat-card-content>
        </mat-card>
      </div>

      <!-- Fila inferior: Alertas + Próximos servicios + Riesgo predictivo -->
      <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">

        <mat-card>
          <mat-card-header>
            <mat-card-title class="flex items-center gap-2">
              <mat-icon class="text-red-500">notifications_active</mat-icon>
              Alertas Abiertas Recientes
            </mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <mat-list *ngIf="openAlerts.length; else noAlerts">
              <ng-container *ngFor="let alert of openAlerts; let last = last">
                <mat-list-item>
                  <mat-icon matListItemIcon [ngClass]="severityClass(alert.severity)">
                    {{ severityIcon(alert.severity) }}
                  </mat-icon>
                  <div matListItemTitle class="font-medium text-sm">{{ alert.title }}</div>
                  <div matListItemLine class="text-xs text-gray-500">{{ alert.message }}</div>
                </mat-list-item>
                <mat-divider *ngIf="!last"></mat-divider>
              </ng-container>
            </mat-list>
            <ng-template #noAlerts>
              <p class="text-gray-400 text-sm p-4">Sin alertas abiertas — ¡todo en orden!</p>
            </ng-template>
          </mat-card-content>
        </mat-card>

        <mat-card>
          <mat-card-header>
            <mat-card-title class="flex items-center gap-2">
              <mat-icon class="text-blue-500">event</mat-icon>
              Próximos Servicios
            </mat-card-title>
          </mat-card-header>
          <mat-card-content>
            <mat-list *ngIf="upcomingRecords.length; else noUpcoming">
              <ng-container *ngFor="let rec of upcomingRecords; let last = last">
                <mat-list-item>
                  <mat-icon matListItemIcon class="text-orange-500">build</mat-icon>
                  <div matListItemTitle class="text-sm font-medium">{{ vehicleName(rec.vehicleId) }}</div>
                  <div matListItemLine class="text-xs text-gray-500">{{ rec.plannedDate | date:'dd/MM/yyyy' }} · {{ typeLabels[rec.type] || rec.type }}</div>
                </mat-list-item>
                <mat-divider *ngIf="!last"></mat-divider>
              </ng-container>
            </mat-list>
            <ng-template #noUpcoming>
              <p class="text-gray-400 text-sm p-4">Sin órdenes planificadas.</p>
            </ng-template>
            <mat-divider></mat-divider>
            <p class="text-xs font-semibold text-gray-500 uppercase mt-3 mb-1 px-2">Pronóstico (modelo predictivo)</p>
            <mat-list *ngIf="nextPredictions.length; else noForecast">
              <mat-list-item *ngFor="let p of nextPredictions">
                <mat-icon matListItemIcon [ngClass]="p.daysRemaining < 0 ? 'text-red-500' : 'text-purple-500'">schedule</mat-icon>
                <div matListItemTitle class="text-sm font-medium">{{ p.plate }} · {{ p.component }}</div>
                <div matListItemLine class="text-xs text-gray-500">
                  {{ p.daysRemaining < 0 ? 'Vencido' : (p.estimatedDate | date:'dd/MM/yyyy') }} · faltan {{ p.kmRemaining | number }} km
                </div>
              </mat-list-item>
            </mat-list>
            <ng-template #noForecast><p class="text-gray-400 text-sm p-2">Sin predicciones disponibles.</p></ng-template>
          </mat-card-content>
        </mat-card>

        <mat-card>
          <mat-card-header>
            <mat-card-title class="flex items-center gap-2">
              <mat-icon class="text-purple-500">psychology</mat-icon>
              Riesgo Predictivo (IA)
            </mat-card-title>
            <mat-card-subtitle>Índice de riesgo de falla por vehículo (IR = w₁·C + w₂·Ff)</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content class="space-y-3 mt-2">
            <div *ngFor="let item of riskScores">
              <div class="flex justify-between text-sm mb-1">
                <a [routerLink]="['/vehicles', item.vehicleId]" class="hover:underline">{{ item.label }} ({{ item.plate }})</a>
                <span [ngClass]="item.riskLevel === 'HIGH' ? 'text-red-500 font-bold' : item.riskLevel === 'MEDIUM' ? 'text-orange-500' : 'text-green-600'">
                  {{ item.riskIndex | number:'1.2-2' }} · {{ riskLabels[item.riskLevel] }}
                </span>
              </div>
              <mat-progress-bar
                mode="determinate"
                [value]="item.riskIndex * 100"
                [color]="item.riskLevel === 'HIGH' ? 'warn' : item.riskLevel === 'MEDIUM' ? 'accent' : 'primary'">
              </mat-progress-bar>
              <p class="text-xs text-gray-400 mt-1">Componente crítico: {{ item.criticalComponent }}</p>
            </div>
            <p *ngIf="!riskScores.length" class="text-gray-400 text-sm">Sin predicciones: registre vehículos y planes de mantenimiento.</p>
            <a routerLink="/analytics" class="text-xs text-primary-600 underline">Ver análisis predictivo completo</a>
          </mat-card-content>
        </mat-card>

      </div>
    </div>
  `
})
export class DashboardComponent implements OnInit, AfterViewInit, OnDestroy {
  @ViewChild('maintenanceChart', { static: false }) maintenanceChartRef!: ElementRef;
  @ViewChild('statusChart', { static: false }) statusChartRef!: ElementRef;

  summary: DashboardSummary | null = null;
  kpis: KpiResponse | null = null;
  openAlerts: Alert[] = [];
  upcomingRecords: MaintenanceRecord[] = [];
  nextPredictions: Prediction[] = [];
  riskScores: VehicleRisk[] = [];
  vehiclesById = new Map<string, Vehicle>();
  overdueCount = 0;

  periodFrom = '';
  periodTo = '';
  today = startOfToday();

  typeLabels = MAINTENANCE_TYPE_LABELS;
  riskLabels = RISK_LABELS;

  kpiCards: { label: string; value: string; icon: string; color: string; hint: string }[] = [];

  /** Estado de las tarjetas superiores: se muestran siempre (cargando, valor o error) */
  summaryState: 'loading' | 'ready' | 'error' = 'loading';
  openAlertCount = 0;
  statCards: { label: string; value: number; icon: string; gradient: string; link: string; linkLabel: string }[] = [];
  periodPresets = [
    { label: '30 días', days: 30 },
    { label: '90 días', days: 90 },
    { label: '6 meses', days: 182 },
    { label: '12 meses', days: 365 }
  ];
  activePreset: number | null = null;
  periodDays = 0;

  private maintenanceChart: Chart | null = null;
  private statusChart: Chart | null = null;
  private destroy$ = new Subject<void>();

  constructor(
    private dashboardService: DashboardService,
    private alertService: AlertService,
    private maintenanceService: MaintenanceService,
    private predictionService: PredictionService,
    private vehicleService: VehicleService,
    private inventoryService: InventoryService,
    private zone: NgZone
  ) {
    Chart.register(...registerables);
    this.buildStatCards(null, 0, 0);
  }

  ngOnInit(): void {
    this.loadSummaryCards();
    this.loadUpcomingRecords();
    this.loadPredictions();
    this.loadKpis();
    this.vehicleService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(vehicles => this.vehiclesById = new Map(vehicles.map(v => [v.id, v])));
  }

  ngAfterViewInit(): void {
    // Chart.js fuera de la zona de Angular: su ajuste de tamaño no dispara la
    // detección de cambios (antes provocaba redibujos continuos del panel).
    this.zone.runOutsideAngular(() => this.initCharts());
    this.updateCharts();
  }

  loadKpis(): void {
    this.dashboardService.getKpis(this.periodFrom || undefined, this.periodTo || undefined)
      .pipe(takeUntil(this.destroy$))
      .subscribe(k => {
        this.kpis = k;
        this.periodFrom = k.from;
        this.periodTo = k.to;
        this.periodDays = Math.round((Date.parse(k.to) - Date.parse(k.from)) / 86400000) + 1;
        this.activePreset = this.periodPresets.some(p => p.days === this.periodDays) && k.to === toIsoDate(startOfToday())
          ? this.periodDays : null;
        this.kpiCards = [
          { label: 'Disponibilidad', value: `${k.fleetAvailability.toFixed(1)} %`, icon: 'verified', color: 'text-green-600',
            hint: 'A = MTBF / (MTBF + MTTR) × 100' },
          { label: 'MTBF', value: `${k.mtbfDays.toFixed(1)} días`, icon: 'timelapse', color: 'text-blue-600',
            hint: 'Tiempo medio entre fallas = tiempo de operación / número de fallas' },
          { label: 'MTTR', value: `${k.mttrDays.toFixed(1)} días`, icon: 'build_circle', color: 'text-orange-500',
            hint: 'Tiempo medio de reparación de las órdenes correctivas cerradas' },
          { label: 'Mant. planificado', value: `${k.plannedPercentage.toFixed(1)} %`, icon: 'event_available', color: 'text-purple-600',
            hint: 'Porcentaje de mantenimientos preventivos y predictivos sobre el total' },
          { label: 'Frecuencia de fallas', value: `${k.failureFrequency.toFixed(2)}`, icon: 'report_problem', color: 'text-red-500',
            hint: 'Fallas (correctivos) por vehículo por mes' }
        ];
        this.updateCharts();
      });
  }

  applyPreset(days: number): void {
    this.periodTo = toIsoDate(startOfToday());
    this.periodFrom = toIsoDate(addDays(startOfToday(), -(days - 1)));
    this.loadKpis();
  }

  onPeriodChange(range: DateRangeValue): void {
    this.periodFrom = range.from;
    this.periodTo = range.to;
    this.loadKpis();
  }

  vehicleName(vehicleId: string): string {
    const v = this.vehiclesById.get(vehicleId);
    return v ? `${v.plate} · ${v.brand} ${v.model}` : 'Vehículo no disponible';
  }

  private loadPredictions(): void {
    this.predictionService.getVehicleRisks()
      .pipe(takeUntil(this.destroy$))
      .subscribe(risks => this.riskScores = risks.slice(0, 5));
    this.predictionService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(predictions => {
        this.nextPredictions = [...predictions]
          .sort((a, b) => a.daysRemaining - b.daysRemaining)
          .slice(0, 4);
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.zone.runOutsideAngular(() => {
      this.maintenanceChart?.destroy();
      this.statusChart?.destroy();
    });
  }

  /**
   * Carga juntos los cuatro totales de las tarjetas. Antes cada valor llegaba por
   * separado y, si una petición fallaba (por ejemplo al renovarse el token), la
   * tarjeta quedaba vacía; ahora se reintenta y, si aun así falla, se informa.
   */
  loadSummaryCards(): void {
    this.summaryState = 'loading';
    forkJoin({
      summary: this.dashboardService.getSummary().pipe(retry({ count: 2, delay: 800 })),
      alerts: this.alertService.getAll(true).pipe(retry({ count: 2, delay: 800 })),
      // Repuestos en rojo del semáforo; si el cálculo EOQ no responde se usa el stock mínimo del resumen.
      planning: this.inventoryService.getPlanning().pipe(catchError(() => of(null)))
    }).pipe(takeUntil(this.destroy$)).subscribe({
      next: ({ summary, alerts, planning }) => {
        this.summary = summary;
        this.openAlertCount = alerts.length;
        this.openAlerts = alerts.slice(0, 5);
        const toReorder = planning ? planning.filter(p => p.status === 'RED').length : summary.lowStockParts;
        this.buildStatCards(summary, toReorder, alerts.length);
        this.summaryState = 'ready';
        this.updateCharts();
      },
      error: () => this.summaryState = 'error'
    });
  }

  private buildStatCards(summary: DashboardSummary | null, toReorder: number, alerts: number): void {
    this.statCards = [
      { label: 'Total de vehículos', value: summary?.totalVehicles ?? 0, icon: 'directions_car',
        gradient: 'from-blue-500 to-blue-600', link: '/vehicles', linkLabel: 'Ver todos' },
      { label: 'Mantenimientos pendientes', value: summary?.plannedMaintenances ?? 0, icon: 'build',
        gradient: 'from-orange-500 to-orange-600', link: '/maintenance', linkLabel: 'Ver agenda' },
      { label: 'Repuestos por reponer', value: toReorder, icon: 'inventory_2',
        gradient: 'from-red-500 to-red-600', link: '/spare-parts', linkLabel: 'Ver semáforo' },
      { label: 'Alertas abiertas', value: alerts, icon: 'notifications_active',
        gradient: 'from-purple-500 to-purple-600', link: '/alerts', linkLabel: 'Ver alertas' }
    ];
  }

  private loadUpcomingRecords(): void {
    this.maintenanceService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(data => {
        this.upcomingRecords = data
          .filter(r => r.status === 'PLANNED')
          .sort((a, b) => a.plannedDate.localeCompare(b.plannedDate))
          .slice(0, 5);
      });
    this.maintenanceService.getAll(true)
      .pipe(takeUntil(this.destroy$))
      .subscribe(data => {
        this.overdueCount = data.length;
        this.updateCharts();
      });
  }

  private initCharts(): void {
    this.initMaintenanceTrendChart();
    this.initStatusChart();
  }

  private initMaintenanceTrendChart(): void {
    const ctx = this.maintenanceChartRef.nativeElement.getContext('2d');
    this.maintenanceChart = new Chart(ctx, {
      type: 'line',
      data: {
        labels: [],
        datasets: [
          {
            label: 'Preventivo',
            data: [],
            borderColor: 'rgb(59,130,246)',
            backgroundColor: 'rgba(59,130,246,0.1)',
            tension: 0.4
          },
          {
            label: 'Predictivo',
            data: [],
            borderColor: 'rgb(147,51,234)',
            backgroundColor: 'rgba(147,51,234,0.1)',
            tension: 0.4
          },
          {
            label: 'Correctivo',
            data: [],
            borderColor: 'rgb(239,68,68)',
            backgroundColor: 'rgba(239,68,68,0.1)',
            tension: 0.4
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { position: 'top' } },
        scales: { y: { beginAtZero: true } }
      }
    });
  }

  private initStatusChart(): void {
    const ctx = this.statusChartRef.nativeElement.getContext('2d');
    this.statusChart = new Chart(ctx, {
      type: 'doughnut',
      data: {
        labels: ['Planificado', 'En Progreso', 'Completado', 'Vencido'],
        datasets: [{
          data: [0, 0, 0, 0],
          backgroundColor: ['#3b82f6', '#f59e0b', '#22c55e', '#ef4444']
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { position: 'right' } }
      }
    });
  }

  /** Actualiza los gráficos con los datos reales de KPI y del resumen */
  private updateCharts(): void {
    this.zone.runOutsideAngular(() => this.applyChartData());
  }

  private applyChartData(): void {
    if (this.maintenanceChart && this.kpis) {
      const months = this.kpis.monthly;
      this.maintenanceChart.data.labels = months.map(m => this.monthLabel(m.month));
      this.maintenanceChart.data.datasets[0].data = months.map(m => m.preventive);
      this.maintenanceChart.data.datasets[1].data = months.map(m => m.predictive);
      this.maintenanceChart.data.datasets[2].data = months.map(m => m.corrective);
      this.maintenanceChart.update();
    }
    if (this.statusChart && this.summary) {
      this.statusChart.data.datasets[0].data = [
        this.summary.plannedMaintenances,
        this.summary.inProgressMaintenances,
        this.summary.completedMaintenances,
        this.overdueCount
      ];
      this.statusChart.update();
    }
  }

  private monthLabel(yearMonth: string): string {
    const names = ['Ene', 'Feb', 'Mar', 'Abr', 'May', 'Jun', 'Jul', 'Ago', 'Sep', 'Oct', 'Nov', 'Dic'];
    const [year, month] = yearMonth.split('-');
    return `${names[Number(month) - 1]} ${year.slice(2)}`;
  }

  severityClass(severity: string): string {
    const map: Record<string, string> = {
      HIGH: 'text-red-500',
      CRITICAL: 'text-red-700',
      MEDIUM: 'text-orange-500',
      LOW: 'text-green-500'
    };
    return map[severity] ?? 'text-gray-500';
  }

  severityIcon(severity: string): string {
    const map: Record<string, string> = {
      HIGH: 'error',
      CRITICAL: 'dangerous',
      MEDIUM: 'warning',
      LOW: 'info'
    };
    return map[severity] ?? 'circle';
  }
}
