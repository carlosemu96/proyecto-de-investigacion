import { Component, ElementRef, NgZone, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { Chart, registerables } from 'chart.js';

import { ModelEvaluation, EvaluationSample } from '../../../core/models/model-evaluation.model';
import { ModelEvaluationService } from '../../../core/services/model-evaluation.service';
import { VehicleService } from '../../../core/services/vehicle.service';
import { Vehicle } from '../../../core/models/vehicle.model';
import { ReportFormat, ReportService } from '../../../core/services/report.service';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { startOfToday } from '../../../shared/utils/date-utils';

/**
 * Precisión del modelo predictivo (backtesting): error de la fecha estimada
 * frente a la real y matriz de confusión del nivel de riesgo.
 */
@Component({
  selector: 'app-model-evaluation',
  standalone: true,
  imports: [
    CommonModule, FormsModule, MatCardModule, MatButtonModule, MatIconModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, MatTableModule, MatTooltipModule, MatButtonToggleModule,
    MatSnackBarModule, MatProgressBarModule, DateRangeFilterComponent
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap justify-between items-start gap-3">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Precisión del Modelo Predictivo</h1>
          <p class="text-gray-600 max-w-3xl">
            Se "retrocede el reloj" antes de cada servicio real, se recalcula la predicción solo con los datos
            disponibles en ese momento y se compara con lo que ocurrió.
          </p>
        </div>
        <div class="flex gap-2">
          <button mat-stroked-button (click)="download('pdf')" [disabled]="downloading"><mat-icon>picture_as_pdf</mat-icon> PDF</button>
          <button mat-stroked-button (click)="download('xlsx')" [disabled]="downloading"><mat-icon>table_view</mat-icon> Excel</button>
        </div>
      </div>

      <mat-card>
        <mat-card-content class="p-4 grid grid-cols-1 md:grid-cols-6 gap-3 items-start">
          <app-date-range-filter class="md:col-span-2" label="Servicios realizados entre" [from]="from" [to]="to"
                                 [max]="today" [compact]="true" (rangeChange)="onRange($event)" />
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Vehículo</mat-label>
            <mat-select [(ngModel)]="vehicleId" (ngModelChange)="load()">
              <mat-option value="">Toda la flota</mat-option>
              <mat-option *ngFor="let v of vehicles" [value]="v.id">{{ v.plate }} · {{ v.brand }} {{ v.model }}</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Anticipación del corte</mat-label>
            <mat-select [(ngModel)]="leadDays" (ngModelChange)="load()">
              <mat-option *ngFor="let d of [7, 15, 30, 60]" [value]="d">{{ d }} días antes</mat-option>
            </mat-select>
            <mat-hint>Cuánto antes del servicio se predice</mat-hint>
          </mat-form-field>
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Horizonte de alerta</mat-label>
            <mat-select [(ngModel)]="horizonDays" (ngModelChange)="load()">
              <mat-option *ngFor="let d of [7, 15, 30, 60]" [value]="d">{{ d }} días</mat-option>
            </mat-select>
          </mat-form-field>
          <div>
            <p class="text-xs text-gray-500 mb-1">Umbral de alerta</p>
            <mat-button-toggle-group [(ngModel)]="threshold" (ngModelChange)="load()">
              <mat-button-toggle value="MEDIUM">Medio</mat-button-toggle>
              <mat-button-toggle value="HIGH">Alto</mat-button-toggle>
            </mat-button-toggle-group>
          </div>
        </mat-card-content>
        <mat-progress-bar *ngIf="loading" mode="indeterminate"></mat-progress-bar>
      </mat-card>

      <ng-container *ngIf="result as r">
        <!-- Interpretacion -->
        <div class="rounded-lg border border-primary-100 bg-primary-50 p-4 space-y-1">
          <p class="font-semibold text-primary-800 flex items-center gap-2"><mat-icon>insights</mat-icon> Lectura de los resultados</p>
          <p *ngFor="let line of r.interpretation" class="text-sm text-primary-900">{{ line }}</p>
        </div>

        <!-- KPIs de error de fecha -->
        <div class="grid grid-cols-2 md:grid-cols-6 gap-4">
          <mat-card class="p-4" *ngFor="let k of kpiCards; trackBy: trackByLabel" [matTooltip]="k.help">
            <p class="text-xs text-gray-500 uppercase">{{ k.label }}</p>
            <p class="text-2xl font-bold" [ngClass]="k.color">{{ k.value }}</p>
            <p class="text-xs text-gray-500">{{ k.sub }}</p>
          </mat-card>
        </div>

        <div class="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <!-- Distribucion del error -->
          <mat-card>
            <mat-card-header><mat-card-title>Distribución del error (días)</mat-card-title>
              <mat-card-subtitle>Real − estimada: negativo = el servicio llegó antes de lo estimado</mat-card-subtitle>
            </mat-card-header>
            <mat-card-content class="p-4">
              <div class="relative h-64 w-full"><canvas #errorChart></canvas></div>
            </mat-card-content>
          </mat-card>

          <!-- Matriz de confusion -->
          <mat-card>
            <mat-card-header><mat-card-title>Matriz de confusión del riesgo</mat-card-title>
              <mat-card-subtitle>
                {{ r.classification.evaluations }} evaluaciones mensuales · riesgo ≥ {{ r.riskThreshold === 'HIGH' ? 'Alto' : 'Medio' }}
                vs. intervención real en {{ r.horizonDays }} días
              </mat-card-subtitle>
            </mat-card-header>
            <mat-card-content class="p-4">
              <div class="grid grid-cols-[auto_1fr_1fr] gap-2 text-center text-sm">
                <div></div>
                <div class="font-semibold text-gray-600">Hubo intervención</div>
                <div class="font-semibold text-gray-600">No hubo</div>
                <div class="font-semibold text-gray-600 self-center text-right pr-2">Alerta</div>
                <div class="rounded-lg bg-green-100 text-green-900 p-4">
                  <p class="text-2xl font-bold">{{ r.classification.truePositives }}</p><p class="text-xs">Verdaderos positivos</p>
                </div>
                <div class="rounded-lg bg-amber-100 text-amber-900 p-4">
                  <p class="text-2xl font-bold">{{ r.classification.falsePositives }}</p><p class="text-xs">Falsos positivos</p>
                </div>
                <div class="font-semibold text-gray-600 self-center text-right pr-2">Sin alerta</div>
                <div class="rounded-lg bg-red-100 text-red-900 p-4">
                  <p class="text-2xl font-bold">{{ r.classification.falseNegatives }}</p><p class="text-xs">Falsos negativos</p>
                </div>
                <div class="rounded-lg bg-gray-100 text-gray-800 p-4">
                  <p class="text-2xl font-bold">{{ r.classification.trueNegatives }}</p><p class="text-xs">Verdaderos negativos</p>
                </div>
              </div>
              <div class="grid grid-cols-5 gap-2 mt-4 text-center">
                <div *ngFor="let m of classCards; trackBy: trackByLabel" [matTooltip]="m.help">
                  <p class="text-xs text-gray-500">{{ m.label }}</p>
                  <p class="text-lg font-semibold">{{ pct(m.value) }}</p>
                </div>
              </div>
            </mat-card-content>
          </mat-card>
        </div>

        <!-- Por componente -->
        <mat-card>
          <mat-card-header><mat-card-title>Precisión por componente</mat-card-title></mat-card-header>
          <mat-card-content class="p-0 overflow-x-auto">
            <table mat-table [dataSource]="r.byComponent" class="w-full">
              <ng-container matColumnDef="component">
                <th mat-header-cell *matHeaderCellDef>Componente</th>
                <td mat-cell *matCellDef="let c">{{ c.component }}</td>
              </ng-container>
              <ng-container matColumnDef="samples">
                <th mat-header-cell *matHeaderCellDef class="!text-right">Servicios</th>
                <td mat-cell *matCellDef="let c" class="text-right">{{ c.samples }}</td>
              </ng-container>
              <ng-container matColumnDef="mae">
                <th mat-header-cell *matHeaderCellDef class="!text-right">MAE (días)</th>
                <td mat-cell *matCellDef="let c" class="text-right">{{ num(c.maeDays) }}</td>
              </ng-container>
              <ng-container matColumnDef="bias">
                <th mat-header-cell *matHeaderCellDef class="!text-right">Sesgo (días)</th>
                <td mat-cell *matCellDef="let c" class="text-right">{{ num(c.biasDays) }}</td>
              </ng-container>
              <ng-container matColumnDef="within">
                <th mat-header-cell *matHeaderCellDef>Aciertos ±15 días</th>
                <td mat-cell *matCellDef="let c">
                  <div class="flex items-center gap-2">
                    <div class="h-2 w-32 rounded bg-gray-200 overflow-hidden">
                      <div class="h-2" [style.width.%]="c.within15 ?? 0"
                           [ngClass]="(c.within15 ?? 0) >= 80 ? 'bg-green-500' : (c.within15 ?? 0) >= 60 ? 'bg-amber-500' : 'bg-red-500'"></div>
                    </div>
                    <span class="text-sm">{{ pct(c.within15) }}</span>
                  </div>
                </td>
              </ng-container>
              <ng-container matColumnDef="maeKm">
                <th mat-header-cell *matHeaderCellDef class="!text-right">MAE (km)</th>
                <td mat-cell *matCellDef="let c" class="text-right">{{ c.maeKm == null ? 'N/D' : (c.maeKm | number:'1.0-0') }}</td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="componentColumns"></tr>
              <tr mat-row *matRowDef="let row; columns: componentColumns;"></tr>
            </table>
            <p *ngIf="!r.byComponent.length" class="text-center text-gray-500 py-6">
              Sin servicios repetidos para evaluar. Cargue los datos de prueba en Configuración o registre más historial.
            </p>
          </mat-card-content>
        </mat-card>

        <!-- Detalle -->
        <mat-card *ngIf="r.samples.length">
          <mat-card-header>
            <mat-card-title>Detalle de servicios evaluados</mat-card-title>
            <mat-card-subtitle>Mostrando {{ visibleSamples.length }} de {{ r.samples.length }} (ordenados por mayor error)</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content class="p-0 overflow-x-auto">
            <table mat-table [dataSource]="visibleSamples" [trackBy]="trackBySample" class="w-full text-sm">
              <ng-container matColumnDef="plate">
                <th mat-header-cell *matHeaderCellDef>Vehículo</th>
                <td mat-cell *matCellDef="let s"><span class="font-mono">{{ s.plate }}</span> <span class="text-gray-500">{{ s.vehicleLabel }}</span></td>
              </ng-container>
              <ng-container matColumnDef="component">
                <th mat-header-cell *matHeaderCellDef>Componente</th>
                <td mat-cell *matCellDef="let s">{{ s.component }}</td>
              </ng-container>
              <ng-container matColumnDef="asOf">
                <th mat-header-cell *matHeaderCellDef>Corte</th>
                <td mat-cell *matCellDef="let s">{{ s.asOf | date:'dd/MM/yyyy' }}</td>
              </ng-container>
              <ng-container matColumnDef="estimated">
                <th mat-header-cell *matHeaderCellDef>Estimada</th>
                <td mat-cell *matCellDef="let s">{{ s.estimatedDate | date:'dd/MM/yyyy' }}</td>
              </ng-container>
              <ng-container matColumnDef="actual">
                <th mat-header-cell *matHeaderCellDef>Real</th>
                <td mat-cell *matCellDef="let s">{{ s.actualDate | date:'dd/MM/yyyy' }}</td>
              </ng-container>
              <ng-container matColumnDef="error">
                <th mat-header-cell *matHeaderCellDef class="!text-right">Error (días)</th>
                <td mat-cell *matCellDef="let s" class="text-right font-semibold"
                    [ngClass]="abs(s.errorDays) <= 7 ? 'text-green-700' : abs(s.errorDays) <= 30 ? 'text-amber-700' : 'text-red-700'">
                  {{ s.errorDays > 0 ? '+' : '' }}{{ s.errorDays }}
                </td>
              </ng-container>
              <ng-container matColumnDef="errorKm">
                <th mat-header-cell *matHeaderCellDef class="!text-right">Error (km)</th>
                <td mat-cell *matCellDef="let s" class="text-right">{{ s.errorKm == null ? '—' : (s.errorKm | number:'1.0-0') }}</td>
              </ng-container>
              <ng-container matColumnDef="risk">
                <th mat-header-cell *matHeaderCellDef>Riesgo al corte</th>
                <td mat-cell *matCellDef="let s">
                  <span class="text-xs px-2 py-0.5 rounded-full" [ngClass]="riskClass(s.riskLevel)">{{ riskLabel(s.riskLevel) }}</span>
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="sampleColumns"></tr>
              <tr mat-row *matRowDef="let row; columns: sampleColumns;"></tr>
            </table>
            <div class="text-center py-2" *ngIf="visibleSamples.length < r.samples.length">
              <button mat-button (click)="showAll = true; updateVisible()">Ver todos</button>
            </div>
          </mat-card-content>
        </mat-card>
      </ng-container>
    </div>
  `
})
export class ModelEvaluationComponent implements OnInit, OnDestroy {
  @ViewChild('errorChart') errorChartRef?: ElementRef<HTMLCanvasElement>;

  result: ModelEvaluation | null = null;
  vehicles: Vehicle[] = [];
  loading = false;
  downloading = false;
  from = '';
  to = '';
  today = startOfToday();
  vehicleId = '';
  leadDays = 30;
  horizonDays = 30;
  threshold: 'MEDIUM' | 'HIGH' = 'MEDIUM';
  showAll = false;
  visibleSamples: EvaluationSample[] = [];
  kpiCards: { label: string; value: string; sub: string; help: string; color: string }[] = [];
  classCards: { label: string; value: number | null; help: string }[] = [];
  componentColumns = ['component', 'samples', 'mae', 'bias', 'within', 'maeKm'];
  sampleColumns = ['plate', 'component', 'asOf', 'estimated', 'actual', 'error', 'errorKm', 'risk'];

  private chart: Chart | null = null;
  private requestId = 0;

  constructor(
    private evaluationService: ModelEvaluationService,
    private vehicleService: VehicleService,
    private reportService: ReportService,
    private snackBar: MatSnackBar,
    private zone: NgZone
  ) {
    Chart.register(...registerables);
  }

  ngOnInit(): void {
    this.vehicleService.getAll().subscribe(list => this.vehicles = list);
    this.load();
  }

  ngOnDestroy(): void {
    this.requestId++;
    this.destroyChart();
  }

  onRange(range: DateRangeValue): void {
    this.from = range.from;
    this.to = range.to;
    this.load();
  }

  load(): void {
    // Solo se usa la respuesta de la última consulta (evita carreras al cambiar filtros rápido).
    const id = ++this.requestId;
    this.loading = true;
    this.evaluationService.evaluate({
      from: this.from || undefined,
      to: this.to || undefined,
      vehicleId: this.vehicleId || undefined,
      leadDays: this.leadDays,
      horizonDays: this.horizonDays,
      threshold: this.threshold
    }).subscribe({
      next: result => {
        if (id !== this.requestId) return;
        this.destroyChart();
        this.result = result;
        this.kpiCards = this.kpis(result);
        this.classCards = this.classMetrics(result);
        this.loading = false;
        this.updateVisible();
        setTimeout(() => this.renderChart());
      },
      error: err => {
        if (id !== this.requestId) return;
        this.loading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo evaluar el modelo'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  updateVisible(): void {
    const sorted = [...(this.result?.samples ?? [])].sort((a, b) => Math.abs(b.errorDays) - Math.abs(a.errorDays));
    this.visibleSamples = this.showAll ? sorted : sorted.slice(0, 25);
  }

  kpis(r: ModelEvaluation): { label: string; value: string; sub: string; help: string; color: string }[] {
    const g = r.regression;
    const good = (v: number | null, limit: number) => v == null ? 'text-gray-400' : v >= limit ? 'text-green-700' : 'text-amber-700';
    return [
      { label: 'Servicios evaluados', value: String(g.samples), sub: `${g.kmSamples} con km`, help: 'Servicios preventivos con un servicio previo del mismo componente', color: 'text-gray-900' },
      { label: 'MAE', value: `${this.num(g.maeDays)} d`, sub: `Mediana ${this.num(g.medianAbsDays)} d`, help: 'Error absoluto medio entre la fecha estimada y la real', color: 'text-gray-900' },
      { label: 'RMSE', value: `${this.num(g.rmseDays)} d`, sub: 'Penaliza errores grandes', help: 'Raíz del error cuadrático medio', color: 'text-gray-900' },
      { label: 'Sesgo', value: `${(g.biasDays ?? 0) > 0 ? '+' : ''}${this.num(g.biasDays)} d`, sub: (g.biasDays ?? 0) >= 0 ? 'Servicios después de lo estimado' : 'Servicios antes de lo estimado', help: 'Promedio de (real − estimada)', color: 'text-gray-900' },
      { label: 'Aciertos ±15 días', value: this.pct(g.within15), sub: `±7: ${this.pct(g.within7)} · ±30: ${this.pct(g.within30)}`, help: 'Porcentaje de estimaciones con error menor o igual a 15 días', color: good(g.within15, 80) },
      { label: 'MAE kilometraje', value: g.maeKm == null ? 'N/D' : `${Math.round(g.maeKm).toLocaleString('es')} km`, sub: `Sesgo ${g.biasKm == null ? 'N/D' : Math.round(g.biasKm).toLocaleString('es')} km`, help: 'Error absoluto medio entre el km objetivo y el km real del servicio', color: 'text-gray-900' }
    ];
  }

  classMetrics(r: ModelEvaluation): { label: string; value: number | null; help: string }[] {
    const c = r.classification;
    return [
      { label: 'Precisión', value: c.precision, help: 'De las alertas emitidas, cuántas terminaron en intervención' },
      { label: 'Recall', value: c.recall, help: 'De las intervenciones reales, cuántas fueron alertadas' },
      { label: 'Especificidad', value: c.specificity, help: 'De los casos sin intervención, cuántos no generaron alerta' },
      { label: 'Exactitud', value: c.accuracy, help: 'Aciertos sobre el total de evaluaciones' },
      { label: 'F1', value: c.f1, help: 'Media armónica de precisión y recall' }
    ];
  }

  trackByLabel(_: number, item: { label: string }): string {
    return item.label;
  }

  trackBySample(_: number, s: EvaluationSample): string {
    return `${s.vehicleId}|${s.component}|${s.actualDate}`;
  }

  num(value: number | null | undefined): string {
    return value == null ? 'N/D' : value.toLocaleString('es', { maximumFractionDigits: 1 });
  }

  pct(value: number | null | undefined): string {
    return value == null ? 'N/D' : `${value.toLocaleString('es', { maximumFractionDigits: 1 })} %`;
  }

  abs(value: number): number {
    return Math.abs(value);
  }

  riskLabel(level: string | null): string {
    return level === 'HIGH' ? 'Alto' : level === 'MEDIUM' ? 'Medio' : level === 'LOW' ? 'Bajo' : '—';
  }

  riskClass(level: string | null): string {
    return level === 'HIGH' ? 'bg-red-100 text-red-800' : level === 'MEDIUM' ? 'bg-amber-100 text-amber-800' : 'bg-green-100 text-green-800';
  }

  download(format: ReportFormat): void {
    this.downloading = true;
    this.reportService.download('model', format, { from: this.from, to: this.to, vehicleId: this.vehicleId })
      .subscribe({
        next: () => this.downloading = false,
        error: err => {
          this.downloading = false;
          this.snackBar.open(apiErrorMessage(err, 'No se pudo generar el reporte'), 'Cerrar', { duration: 4000 });
        }
      });
  }

  /**
   * Chart.js se ejecuta fuera de la zona de Angular: su observador de tamaño
   * no dispara la detección de cambios (evita el bucle que congelaba la vista).
   */
  private renderChart(): void {
    const canvas = this.errorChartRef?.nativeElement;
    if (!canvas || !this.result) return;
    const buckets = this.result.errorDistribution;
    const colors = buckets.map(b => b.from >= -7 && b.to <= 7 ? '#16a34a'
      : Math.max(Math.abs(b.from), Math.abs(b.to)) <= 30 ? '#f59e0b' : '#dc2626');
    this.zone.runOutsideAngular(() => {
      this.destroyChart();
      this.chart = new Chart(canvas, {
        type: 'bar',
        data: {
          labels: buckets.map(b => b.label),
          datasets: [{ label: 'Servicios', data: buckets.map(b => b.count), backgroundColor: colors }]
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          animation: false,
          plugins: { legend: { display: false } },
          scales: {
            y: { beginAtZero: true, ticks: { precision: 0 } },
            x: { title: { display: true, text: 'Error en días (real − estimada)' } }
          }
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
