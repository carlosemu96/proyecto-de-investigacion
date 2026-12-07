import { Component, OnInit, AfterViewInit, ElementRef, ViewChild, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { Subject, forkJoin } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatListModule } from '@angular/material/list';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { Chart, registerables } from 'chart.js';

import { SparePartService } from '../../../core/services/spare-part.service';
import { PredictionService } from '../../../core/services/prediction.service';
import { DashboardService } from '../../../core/services/dashboard.service';
import { PermissionService } from '../../../core/services/permission.service';
import { SparePart } from '../../../core/models/spare-part.model';
import {
  KpiResponse, Prediction, RISK_CLASSES, RISK_LABELS, RiskLevel, VehicleRisk
} from '../../../core/models/prediction.model';
import { apiErrorMessage } from '../../../shared/utils/api-error';

interface Recommendation {
  action: string;
  reason: string;
  urgent: boolean;
}

@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterModule,
    MatCardModule,
    MatIconModule,
    MatButtonModule,
    MatChipsModule,
    MatProgressBarModule,
    MatListModule,
    MatTableModule,
    MatFormFieldModule,
    MatSelectModule,
    MatTooltipModule,
    MatSnackBarModule
  ],
  template: `
    <div class="space-y-6">

      <div class="flex justify-between items-center">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Analítica</h1>
          <p class="text-gray-600">Análisis predictivo, confiabilidad de la flota y tendencias de costos de mantenimiento</p>
        </div>
        <div class="flex gap-2">
          <button mat-stroked-button routerLink="/assistant"><mat-icon>smart_toy</mat-icon> Preguntar a la IA</button>
          <button mat-raised-button color="primary" (click)="recalculate()" [disabled]="recalculating" *ngIf="canManage">
            <mat-icon>autorenew</mat-icon> Recalcular predicciones
          </button>
        </div>
      </div>

      <mat-progress-bar *ngIf="recalculating" mode="indeterminate"></mat-progress-bar>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-purple-500">psychology</mat-icon>
          <mat-card-title>Predicciones de Riesgo de Falla (IA)</mat-card-title>
          <mat-card-subtitle>Índice IR = w₁·C + w₂·Ff por vehículo · bajo (verde), medio (amarillo), alto (rojo)</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="space-y-3 mt-2">
          <div *ngFor="let item of vehicleRisks">
            <div class="flex justify-between text-sm mb-1">
              <div>
                <a class="font-medium hover:underline" [routerLink]="['/vehicles', item.vehicleId]">{{ item.label }} ({{ item.plate }})</a>
                <span class="text-xs text-gray-500 ml-2">
                  Crítico: {{ item.criticalComponent }}
                  <ng-container *ngIf="item.nextMaintenanceDate"> · próximo servicio {{ item.nextMaintenanceDate | date:'dd/MM/yyyy' }}</ng-container>
                  <ng-container *ngIf="item.usageKmPerDay"> · {{ item.usageKmPerDay | number:'1.0-1' }} km/día</ng-container>
                </span>
              </div>
              <span class="text-xs px-2 py-0.5 rounded-full" [ngClass]="riskClasses[item.riskLevel]">
                {{ item.riskIndex | number:'1.2-2' }} · {{ riskLabels[item.riskLevel] }}
              </span>
            </div>
            <mat-progress-bar
              mode="determinate"
              [value]="item.riskIndex * 100"
              [color]="item.riskLevel === 'HIGH' ? 'warn' : item.riskLevel === 'MEDIUM' ? 'accent' : 'primary'">
            </mat-progress-bar>
          </div>
          <p *ngIf="!vehicleRisks.length" class="text-gray-400 text-sm">Sin predicciones: registre vehículos con kilometraje y planes de mantenimiento.</p>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-blue-500">event_note</mat-icon>
          <mat-card-title>Próximos Mantenimientos por Componente</mat-card-title>
          <mat-card-subtitle>Fecha y kilometraje estimados con la tasa de uso (regresión lineal) y los planes de mantenimiento</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-2">
          <div class="flex gap-4 items-center mb-2">
            <mat-form-field subscriptSizing="dynamic" class="w-56">
              <mat-label>Nivel de riesgo</mat-label>
              <mat-select [(ngModel)]="levelFilter" (ngModelChange)="applyFilter()">
                <mat-option value="">Todos</mat-option>
                <mat-option value="HIGH">Alto</mat-option>
                <mat-option value="MEDIUM">Medio</mat-option>
                <mat-option value="LOW">Bajo</mat-option>
              </mat-select>
            </mat-form-field>
            <span class="text-xs text-gray-500">{{ filteredPredictions.length }} componentes</span>
          </div>
          <div class="overflow-x-auto">
            <table mat-table [dataSource]="filteredPredictions" class="w-full">
              <ng-container matColumnDef="vehicle">
                <th mat-header-cell *matHeaderCellDef>Vehículo</th>
                <td mat-cell *matCellDef="let p">
                  <div class="font-medium">{{ p.plate }}</div>
                  <div class="text-xs text-gray-500">{{ p.vehicleLabel }}</div>
                </td>
              </ng-container>
              <ng-container matColumnDef="component">
                <th mat-header-cell *matHeaderCellDef>Componente</th>
                <td mat-cell *matCellDef="let p">
                  {{ p.component }}
                  <div class="text-xs text-gray-400" *ngIf="!p.basedOnHistory" matTooltip="Sin historial del componente: se asumió el último múltiplo del intervalo">último servicio estimado</div>
                </td>
              </ng-container>
              <ng-container matColumnDef="last">
                <th mat-header-cell *matHeaderCellDef>Último servicio</th>
                <td mat-cell *matCellDef="let p" class="text-sm">{{ p.lastServiceDate | date:'dd/MM/yyyy' }}<br><span class="text-xs text-gray-500">{{ p.lastServiceKm | number }} km</span></td>
              </ng-container>
              <ng-container matColumnDef="next">
                <th mat-header-cell *matHeaderCellDef>Próximo (estimado)</th>
                <td mat-cell *matCellDef="let p" class="text-sm">
                  <span [ngClass]="p.daysRemaining < 0 ? 'text-red-600 font-semibold' : ''">
                    {{ p.daysRemaining < 0 ? 'Vencido' : (p.estimatedDate | date:'dd/MM/yyyy') }}
                  </span><br>
                  <span class="text-xs text-gray-500">objetivo {{ p.targetKm | number }} km</span>
                </td>
              </ng-container>
              <ng-container matColumnDef="remaining">
                <th mat-header-cell *matHeaderCellDef>Restante</th>
                <td mat-cell *matCellDef="let p" class="text-sm">{{ p.daysRemaining }} días<br><span class="text-xs text-gray-500">{{ p.kmRemaining | number }} km</span></td>
              </ng-container>
              <ng-container matColumnDef="risk">
                <th mat-header-cell *matHeaderCellDef>Riesgo</th>
                <td mat-cell *matCellDef="let p">
                  <span class="text-xs px-2 py-0.5 rounded-full" [ngClass]="riskClasses[p.riskLevel]"
                        [matTooltip]="'C = ' + p.intervalConsumed + ' · Ff = ' + p.failureFrequency">
                    {{ p.riskIndex | number:'1.2-2' }} · {{ riskLabels[p.riskLevel] }}
                  </span>
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="predictionColumns"></tr>
              <tr mat-row *matRowDef="let row; columns: predictionColumns;"></tr>
            </table>
          </div>
        </mat-card-content>
      </mat-card>

      <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">

        <mat-card>
          <mat-card-header>
            <mat-card-title>Costo Mensual de Mantenimiento</mat-card-title>
            <mat-card-subtitle>Periodo {{ kpis?.from | date:'MM/yyyy' }} – {{ kpis?.to | date:'MM/yyyy' }}</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <canvas #costChart width="400" height="220"></canvas>
          </mat-card-content>
        </mat-card>

        <mat-card>
          <mat-card-header>
            <mat-card-title>Distribución por Tipo de Mantenimiento</mat-card-title>
            <mat-card-subtitle>Preventivo, predictivo y correctivo en el periodo</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <canvas #typeChart width="400" height="220"></canvas>
          </mat-card-content>
        </mat-card>

      </div>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-green-600">verified</mat-icon>
          <mat-card-title>Confiabilidad por Vehículo</mat-card-title>
          <mat-card-subtitle>MTBF, MTTR y disponibilidad (A = MTBF / (MTBF + MTTR) × 100)</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-2 overflow-x-auto">
          <table mat-table [dataSource]="kpis?.vehicleKpis ?? []" class="w-full">
            <ng-container matColumnDef="plate">
              <th mat-header-cell *matHeaderCellDef>Vehículo</th>
              <td mat-cell *matCellDef="let v"><div class="font-medium">{{ v.plate }}</div><div class="text-xs text-gray-500">{{ v.label }}</div></td>
            </ng-container>
            <ng-container matColumnDef="failures">
              <th mat-header-cell *matHeaderCellDef>Fallas</th>
              <td mat-cell *matCellDef="let v">{{ v.failures }}</td>
            </ng-container>
            <ng-container matColumnDef="mtbf">
              <th mat-header-cell *matHeaderCellDef>MTBF (días)</th>
              <td mat-cell *matCellDef="let v">{{ v.mtbfDays | number:'1.0-1' }}</td>
            </ng-container>
            <ng-container matColumnDef="mttr">
              <th mat-header-cell *matHeaderCellDef>MTTR (días)</th>
              <td mat-cell *matCellDef="let v">{{ v.mttrDays | number:'1.0-1' }}</td>
            </ng-container>
            <ng-container matColumnDef="availability">
              <th mat-header-cell *matHeaderCellDef>Disponibilidad</th>
              <td mat-cell *matCellDef="let v">
                <span [ngClass]="v.availability < 95 ? 'text-red-600 font-semibold' : 'text-green-700'">{{ v.availability | number:'1.1-1' }} %</span>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="reliabilityColumns"></tr>
            <tr mat-row *matRowDef="let row; columns: reliabilityColumns;"></tr>
          </table>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-blue-500">lightbulb</mat-icon>
          <mat-card-title>Acciones Recomendadas</mat-card-title>
          <mat-card-subtitle>Generadas a partir de las predicciones y del inventario</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content>
          <mat-list>
            <mat-list-item *ngFor="let rec of recommendations">
              <mat-icon matListItemIcon [ngClass]="rec.urgent ? 'text-red-500' : 'text-blue-500'">
                {{ rec.urgent ? 'priority_high' : 'task_alt' }}
              </mat-icon>
              <div matListItemTitle>{{ rec.action }}</div>
              <div matListItemLine class="text-xs text-gray-500">{{ rec.reason }}</div>
            </mat-list-item>
          </mat-list>
          <p *ngIf="!recommendations.length" class="text-gray-400 text-sm p-4">Sin acciones pendientes: la flota está dentro de sus intervalos.</p>
        </mat-card-content>
      </mat-card>

    </div>
  `
})
export class AnalyticsComponent implements OnInit, AfterViewInit, OnDestroy {
  @ViewChild('costChart', { static: false }) costChartRef!: ElementRef;
  @ViewChild('typeChart', { static: false }) typeChartRef!: ElementRef;

  vehicleRisks: VehicleRisk[] = [];
  predictions: Prediction[] = [];
  filteredPredictions: Prediction[] = [];
  lowStock: SparePart[] = [];
  kpis: KpiResponse | null = null;
  recommendations: Recommendation[] = [];
  levelFilter: RiskLevel | '' = '';
  recalculating = false;
  canManage = false;

  riskLabels = RISK_LABELS;
  riskClasses = RISK_CLASSES;
  predictionColumns = ['vehicle', 'component', 'last', 'next', 'remaining', 'risk'];
  reliabilityColumns = ['plate', 'failures', 'mtbf', 'mttr', 'availability'];

  private costChart: Chart | null = null;
  private typeChart: Chart | null = null;
  private destroy$ = new Subject<void>();

  constructor(
    private sparePartService: SparePartService,
    private predictionService: PredictionService,
    private dashboardService: DashboardService,
    private permissions: PermissionService,
    private snackBar: MatSnackBar
  ) {
    Chart.register(...registerables);
  }

  ngOnInit(): void {
    this.canManage = this.permissions.canManage();
    this.load();
  }

  ngAfterViewInit(): void {
    this.initCostChart();
    this.initTypeChart();
    this.updateCharts();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    this.costChart?.destroy();
    this.typeChart?.destroy();
  }

  load(): void {
    forkJoin({
      risks: this.predictionService.getVehicleRisks(),
      predictions: this.predictionService.getAll(),
      lowStock: this.sparePartService.getLowStock(),
      kpis: this.dashboardService.getKpis()
    }).pipe(takeUntil(this.destroy$)).subscribe({
      next: ({ risks, predictions, lowStock, kpis }) => {
        this.vehicleRisks = risks;
        this.predictions = predictions;
        this.lowStock = lowStock;
        this.kpis = kpis;
        this.applyFilter();
        this.buildRecommendations();
        this.updateCharts();
      },
      error: err => this.snackBar.open(apiErrorMessage(err, 'Error al cargar la analítica'), 'Cerrar', { duration: 3500 })
    });
  }

  recalculate(): void {
    this.recalculating = true;
    this.predictionService.recalculate().subscribe({
      next: result => {
        this.recalculating = false;
        this.snackBar.open(`Predicciones recalculadas (${result.predictions}); alertas nuevas: ${result.alertsCreated}`, 'Cerrar', { duration: 3500 });
        this.load();
      },
      error: err => {
        this.recalculating = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo recalcular'), 'Cerrar', { duration: 3500 });
      }
    });
  }

  applyFilter(): void {
    this.filteredPredictions = this.predictions.filter(p => !this.levelFilter || p.riskLevel === this.levelFilter);
  }

  private buildRecommendations(): void {
    const recs: Recommendation[] = [];
    const sorted = [...this.predictions].sort((a, b) => a.daysRemaining - b.daysRemaining);
    for (const p of sorted) {
      if (p.daysRemaining < 0 || p.kmRemaining < 0) {
        recs.push({ action: `Realizar ${p.component} a ${p.vehicleLabel} (${p.plate})`,
          reason: `Intervalo superado: objetivo ${p.targetKm.toLocaleString()} km, actual ${p.currentKm.toLocaleString()} km`, urgent: true });
      } else if (p.riskLevel === 'HIGH') {
        recs.push({ action: `Programar inspección de ${p.component} para ${p.vehicleLabel} (${p.plate})`,
          reason: `Índice de riesgo ${p.riskIndex.toFixed(2)} (alto); faltan ${p.daysRemaining} días o ${p.kmRemaining.toLocaleString()} km`, urgent: true });
      } else if (p.daysRemaining <= 15) {
        recs.push({ action: `Agendar ${p.component} para ${p.vehicleLabel} (${p.plate})`,
          reason: `Fecha estimada ${p.estimatedDate}; faltan ${p.kmRemaining.toLocaleString()} km`, urgent: false });
      }
    }
    for (const part of this.lowStock) {
      recs.push({ action: `Reponer ${part.name} (${part.sku})`,
        reason: `Stock ${part.stock} por debajo o igual al mínimo (${part.minStock})`, urgent: part.stock === 0 });
    }
    this.recommendations = recs.slice(0, 10);
  }

  private updateCharts(): void {
    if (!this.kpis) return;
    const months = this.kpis.monthly;
    if (this.costChart) {
      this.costChart.data.labels = months.map(m => m.month);
      this.costChart.data.datasets[0].data = months.map(m => m.cost);
      this.costChart.update();
    }
    if (this.typeChart) {
      const sum = (key: 'preventive' | 'predictive' | 'corrective') => months.reduce((acc, m) => acc + m[key], 0);
      this.typeChart.data.datasets[0].data = [sum('preventive'), sum('predictive'), sum('corrective')];
      this.typeChart.update();
    }
  }

  private initCostChart(): void {
    const ctx = this.costChartRef.nativeElement.getContext('2d');
    this.costChart = new Chart(ctx, {
      type: 'bar',
      data: {
        labels: [],
        datasets: [{
          label: 'Costo',
          data: [],
          backgroundColor: 'rgba(99,102,241,0.8)',
          borderColor: 'rgb(99,102,241)',
          borderWidth: 1
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: { y: { beginAtZero: true } }
      }
    });
  }

  private initTypeChart(): void {
    const ctx = this.typeChartRef.nativeElement.getContext('2d');
    this.typeChart = new Chart(ctx, {
      type: 'pie',
      data: {
        labels: ['Preventivo', 'Predictivo', 'Correctivo'],
        datasets: [{
          data: [0, 0, 0],
          backgroundColor: ['#22c55e', '#9333ea', '#ef4444']
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { position: 'bottom' } }
      }
    });
  }
}
