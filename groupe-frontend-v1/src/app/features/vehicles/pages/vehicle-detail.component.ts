import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { Subject } from 'rxjs';
import { takeUntil, switchMap } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatChipsModule } from '@angular/material/chips';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { FormsModule } from '@angular/forms';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

import { VehicleService } from '../../../core/services/vehicle.service';
import { MaintenanceService } from '../../../core/services/maintenance.service';
import { MileageReading, Vehicle } from '../../../core/models/vehicle.model';
import { MaintenanceRecord, MAINTENANCE_TYPE_LABELS } from '../../../core/models/maintenance-record.model';
import { PredictionService } from '../../../core/services/prediction.service';
import { PermissionService } from '../../../core/services/permission.service';
import { Prediction, RISK_CLASSES, RISK_LABELS } from '../../../core/models/prediction.model';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { LoadingSpinnerComponent } from '../../../shared/components/loading-spinner.component';

import { Customer, formatPhone } from '../../../core/models/customer.model';
import { CustomerNotification, NOTIFICATION_STATUS_LABELS, NotificationStatus } from '../../../core/models/notification.model';
import { CustomerService } from '../../../core/services/customer.service';
import { NotificationService } from '../../../core/services/notification.service';

@Component({
  selector: 'app-vehicle-detail',
  standalone: true,
  imports: [
    CommonModule,
    RouterModule,
    MatCardModule,
    MatIconModule,
    MatButtonModule,
    MatDividerModule,
    MatChipsModule,
    MatTableModule,
    MatFormFieldModule,
    MatInputModule,
    MatSnackBarModule,
    MatTooltipModule,
    FormsModule,
    MatDatepickerModule,
    LoadingSpinnerComponent
  ],
  template: `
    <div class="space-y-6">

      <div>
        <button mat-stroked-button routerLink="/vehicles">
          <mat-icon>arrow_back</mat-icon> Volver a Vehículos
        </button>
      </div>

      <mat-card *ngIf="vehicle; else loadingCard">
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-blue-500">directions_car</mat-icon>
          <mat-card-title>{{ vehicle.brand }} {{ vehicle.model }}</mat-card-title>
          <mat-card-subtitle>Patente: {{ vehicle.plate }}</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-4">
          <div class="grid grid-cols-2 md:grid-cols-4 gap-4">
            <div>
              <p class="text-xs text-gray-500">Año</p>
              <p class="font-semibold">{{ vehicle.year }}</p>
            </div>
            <div>
              <p class="text-xs text-gray-500">Kilometraje</p>
              <p class="font-semibold">{{ vehicle.currentMileage | number }} km</p>
            </div>
            <div>
              <p class="text-xs text-gray-500">Estado</p>
              <mat-chip [color]="statusColor(vehicle.status)" selected>{{ statusLabel(vehicle.status) }}</mat-chip>
            </div>
            <div>
              <p class="text-xs text-gray-500">Riesgo de falla</p>
              <span *ngIf="worstPrediction; else noRisk" class="text-xs px-2 py-1 rounded-full"
                    [ngClass]="riskClasses[worstPrediction.riskLevel]">
                {{ worstPrediction.riskIndex | number:'1.2-2' }} · {{ riskLabels[worstPrediction.riskLevel] }}
              </span>
              <ng-template #noRisk><span class="text-sm text-gray-400">Sin predicción</span></ng-template>
            </div>
            <div *ngIf="vehicle.fuelType">
              <p class="text-xs text-gray-500">Combustible</p>
              <p class="font-semibold">{{ vehicle.fuelType }}</p>
            </div>
            <div *ngIf="vehicle.owner">
              <p class="text-xs text-gray-500">Propietario / unidad</p>
              <p class="font-semibold">{{ vehicle.owner }}</p>
            </div>
            <div *ngIf="worstPrediction?.usageKmPerDay">
              <p class="text-xs text-gray-500">Uso promedio</p>
              <p class="font-semibold">{{ worstPrediction?.usageKmPerDay | number:'1.0-1' }} km/día</p>
            </div>
          </div>
        </mat-card-content>
      </mat-card>
      <ng-template #loadingCard>
        <mat-card class="relative h-32">
          <app-loading-spinner [loading]="loading" />
        </mat-card>
      </ng-template>

      <!-- Propietario y avisos al cliente -->
      <mat-card *ngIf="vehicle">
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-primary-600">{{ owner?.customerType === 'COMPANY' ? 'business' : 'person' }}</mat-icon>
          <mat-card-title>Cliente propietario</mat-card-title>
          <mat-card-subtitle *ngIf="!owner">
            {{ vehicle.owner ? vehicle.owner + ' (sin ficha de cliente)' : 'Sin propietario asignado' }}:
            edite el vehículo para asignarle un cliente y poder avisarle.
          </mat-card-subtitle>
          <mat-card-subtitle *ngIf="owner">{{ owner.name }}{{ owner.documentId ? ' · ' + owner.documentId : '' }}</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-3" *ngIf="owner">
          <div class="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm">
            <span *ngIf="owner.contactName"><mat-icon class="!text-base align-middle text-gray-400">badge</mat-icon> {{ owner.contactName }}</span>
            <span><mat-icon class="!text-base align-middle text-gray-400">mail</mat-icon>
              {{ owner.email || 'Sin correo' }}<span *ngIf="owner.email && !owner.notifyEmail" class="text-amber-700"> (no desea correos)</span></span>
            <span><mat-icon class="!text-base align-middle text-gray-400">phone_iphone</mat-icon> {{ owner.phone ? phone(owner.phone) : 'Sin teléfono' }}</span>
          </div>
          <div class="flex flex-wrap gap-2 mt-3" *ngIf="canOperate">
            <button mat-stroked-button (click)="notifyByEmail()" [disabled]="!owner.email || notifying"
                    matTooltip="Envía ahora el estado de mantenimiento por correo">
              <mat-icon>forward_to_inbox</mat-icon> Enviar aviso por correo
            </button>
            <button mat-stroked-button class="!text-green-700" (click)="notifyByWhatsapp()" [disabled]="!owner.phone || notifying"
                    matTooltip="Abre WhatsApp con el mensaje ya redactado">
              <mat-icon>chat</mat-icon> Avisar por WhatsApp
            </button>
          </div>
          <div class="mt-4" *ngIf="notifications.length">
            <p class="text-xs text-gray-500 uppercase mb-1">Últimos avisos</p>
            <div *ngFor="let n of notifications" class="text-sm flex flex-wrap gap-2 items-center py-1 border-b last:border-0">
              <mat-icon class="!text-base" [class.text-blue-600]="n.channel === 'EMAIL'" [class.text-green-600]="n.channel === 'WHATSAPP'">
                {{ n.channel === 'EMAIL' ? 'mail' : 'chat' }}
              </mat-icon>
              <span class="text-gray-500">{{ n.createdAt | date:'dd/MM/yyyy HH:mm' }}</span>
              <span>{{ n.components.join(', ') }}</span>
              <span class="text-xs px-2 rounded-full bg-gray-100">{{ notificationStatus(n.status) }}</span>
            </div>
          </div>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-header>
          <mat-card-title>Historial de Mantenimiento</mat-card-title>
        </mat-card-header>
        <mat-card-content class="p-0">
          <table mat-table [dataSource]="maintenanceHistory" class="w-full">

            <ng-container matColumnDef="type">
              <th mat-header-cell *matHeaderCellDef>Tipo</th>
              <td mat-cell *matCellDef="let r">
                <mat-chip [color]="r.type === 'CORRECTIVE' ? 'warn' : r.type === 'PREDICTIVE' ? 'accent' : 'primary'" selected>
                  {{ typeLabels[r.type] || r.type }}
                </mat-chip>
              </td>
            </ng-container>

            <ng-container matColumnDef="plannedDate">
              <th mat-header-cell *matHeaderCellDef>Fecha Planificada</th>
              <td mat-cell *matCellDef="let r">{{ r.plannedDate }}</td>
            </ng-container>

            <ng-container matColumnDef="status">
              <th mat-header-cell *matHeaderCellDef>Estado</th>
              <td mat-cell *matCellDef="let r">{{ statusLabel(r.status) }}</td>
            </ng-container>

            <ng-container matColumnDef="components">
              <th mat-header-cell *matHeaderCellDef>Componentes</th>
              <td mat-cell *matCellDef="let r" class="text-sm">
                {{ r.components?.join(', ') || '—' }}
                <div class="text-xs text-gray-500" *ngIf="r.mechanic">Mecánico: {{ r.mechanic }}</div>
              </td>
            </ng-container>

            <ng-container matColumnDef="mileage">
              <th mat-header-cell *matHeaderCellDef>Km</th>
              <td mat-cell *matCellDef="let r">{{ r.mileageAtService | number }}</td>
            </ng-container>

            <ng-container matColumnDef="totalCost">
              <th mat-header-cell *matHeaderCellDef>Costo</th>
              <td mat-cell *matCellDef="let r">{{ r.totalCost | currency }}</td>
            </ng-container>

            <ng-container matColumnDef="notes">
              <th mat-header-cell *matHeaderCellDef>Notas</th>
              <td mat-cell *matCellDef="let r" class="text-sm text-gray-500">{{ r.notes }}</td>
            </ng-container>

            <tr mat-header-row *matHeaderRowDef="historyColumns"></tr>
            <tr mat-row *matRowDef="let row; columns: historyColumns;"></tr>
          </table>
          <p *ngIf="!maintenanceHistory.length && !loading" class="text-gray-400 text-sm p-4">Sin mantenimientos registrados.</p>
        </mat-card-content>
      </mat-card>

      <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">

        <!-- Predicciones del vehículo (HU-09 / HU-10) -->
        <mat-card class="lg:col-span-2">
          <mat-card-header>
            <mat-icon mat-card-avatar class="text-purple-500">psychology</mat-icon>
            <mat-card-title>Próximos Mantenimientos (predicción)</mat-card-title>
            <mat-card-subtitle>Por componente, según la tasa de uso y los planes de mantenimiento</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content class="p-0 overflow-x-auto">
            <table mat-table [dataSource]="predictions" class="w-full" *ngIf="predictions.length; else noPredictions">
              <ng-container matColumnDef="component">
                <th mat-header-cell *matHeaderCellDef>Componente</th>
                <td mat-cell *matCellDef="let p">{{ p.component }}</td>
              </ng-container>
              <ng-container matColumnDef="estimatedDate">
                <th mat-header-cell *matHeaderCellDef>Fecha estimada</th>
                <td mat-cell *matCellDef="let p" [ngClass]="p.daysRemaining < 0 ? 'text-red-600 font-semibold' : ''">
                  {{ p.daysRemaining < 0 ? 'Vencido' : (p.estimatedDate | date:'dd/MM/yyyy') }}
                </td>
              </ng-container>
              <ng-container matColumnDef="kmRemaining">
                <th mat-header-cell *matHeaderCellDef>Km restantes</th>
                <td mat-cell *matCellDef="let p">{{ p.kmRemaining | number }}</td>
              </ng-container>
              <ng-container matColumnDef="risk">
                <th mat-header-cell *matHeaderCellDef>Riesgo</th>
                <td mat-cell *matCellDef="let p">
                  <span class="text-xs px-2 py-0.5 rounded-full" [ngClass]="riskClasses[p.riskLevel]">
                    {{ p.riskIndex | number:'1.2-2' }} · {{ riskLabels[p.riskLevel] }}
                  </span>
                </td>
              </ng-container>
              <tr mat-header-row *matHeaderRowDef="predictionColumns"></tr>
              <tr mat-row *matRowDef="let row; columns: predictionColumns;"></tr>
            </table>
            <ng-template #noPredictions>
              <p class="text-gray-400 text-sm p-4">Sin predicciones. Registre lecturas de kilometraje y planes de mantenimiento.</p>
            </ng-template>
          </mat-card-content>
        </mat-card>

        <!-- Historial de kilometraje (HU-04) -->
        <mat-card>
          <mat-card-header>
            <mat-icon mat-card-avatar class="text-blue-500">speed</mat-icon>
            <mat-card-title>Kilometraje</mat-card-title>
            <mat-card-subtitle>Lecturas del odómetro</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content class="mt-2">
            <div *ngIf="canOperate" class="grid grid-cols-2 gap-2 items-start">
              <mat-form-field subscriptSizing="dynamic">
                <mat-label>Fecha</mat-label>
                <input matInput [matDatepicker]="readingPicker" [(ngModel)]="newReadingDate" [max]="todayDate" placeholder="dd/mm/aaaa" />
                <mat-datepicker-toggle matIconSuffix [for]="readingPicker"></mat-datepicker-toggle>
                <mat-datepicker #readingPicker></mat-datepicker>
              </mat-form-field>
              <mat-form-field subscriptSizing="dynamic">
                <mat-label>Km</mat-label>
                <input matInput type="number" [(ngModel)]="newReadingKm" [attr.min]="vehicle?.currentMileage ?? 0" />
              </mat-form-field>
              <button mat-raised-button color="primary" class="col-span-2" (click)="addReading()"
                      [disabled]="!newReadingKm || savingReading">
                <mat-icon>add</mat-icon> Registrar lectura
              </button>
            </div>
            <div class="mt-3 max-h-64 overflow-y-auto">
              <div *ngFor="let r of readings" class="flex justify-between text-sm py-1 border-b border-gray-100">
                <span>{{ r.date | date:'dd/MM/yyyy' }}</span>
                <span class="font-medium">{{ r.mileage | number }} km</span>
              </div>
              <p *ngIf="!readings.length" class="text-gray-400 text-sm">Sin lecturas registradas.</p>
            </div>
          </mat-card-content>
        </mat-card>
      </div>
    </div>
  `
})
export class VehicleDetailComponent implements OnInit, OnDestroy {
  vehicle: Vehicle | null = null;
  maintenanceHistory: MaintenanceRecord[] = [];
  loading = false;
  historyColumns = ['type', 'plannedDate', 'status', 'components', 'mileage', 'totalCost', 'notes'];
  predictionColumns = ['component', 'estimatedDate', 'kmRemaining', 'risk'];
  predictions: Prediction[] = [];
  worstPrediction: Prediction | null = null;
  readings: MileageReading[] = [];
  newReadingDate: Date | null = startOfToday();
  todayDate = startOfToday();
  newReadingKm: number | null = null;
  savingReading = false;
  canOperate = false;
  today = new Date().toISOString().slice(0, 10);

  typeLabels = MAINTENANCE_TYPE_LABELS;
  riskLabels = RISK_LABELS;
  riskClasses = RISK_CLASSES;

  owner: Customer | null = null;
  notifications: CustomerNotification[] = [];
  notifying = false;

  private destroy$ = new Subject<void>();

  constructor(
    private customerService: CustomerService,
    private notificationService: NotificationService,
    private route: ActivatedRoute,
    private vehicleService: VehicleService,
    private maintenanceService: MaintenanceService,
    private predictionService: PredictionService,
    private permissions: PermissionService,
    private snackBar: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.canOperate = this.permissions.canOperate();
    this.loading = true;
    this.route.paramMap.pipe(
      switchMap(params => this.vehicleService.getById(params.get('id') ?? '')),
      takeUntil(this.destroy$)
    ).subscribe(v => {
      this.vehicle = v;
      this.loadOwner(v);
      this.loadHistory(v.id);
      this.loadPredictions(v.id);
      this.loadReadings(v.id);
    });
  }

  addReading(): void {
    if (!this.vehicle || !this.newReadingKm) return;
    this.savingReading = true;
    const id = this.vehicle.id;
    this.vehicleService.addMileage(id, { date: toIsoDate(this.newReadingDate) || undefined, mileage: this.newReadingKm }).subscribe({
      next: v => {
        this.vehicle = v;
        this.savingReading = false;
        this.newReadingKm = null;
        this.snackBar.open('Lectura registrada; predicciones actualizadas', 'Cerrar', { duration: 2500 });
        this.loadReadings(id);
        this.loadPredictions(id);
      },
      error: err => {
        this.savingReading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo registrar la lectura'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  phone(value: string): string {
    return formatPhone(value);
  }

  notificationStatus(status: NotificationStatus): string {
    return NOTIFICATION_STATUS_LABELS[status] ?? status;
  }

  notifyByEmail(): void {
    if (!this.vehicle) return;
    this.notifying = true;
    this.notificationService.sendEmail(this.vehicle.id).subscribe({
      next: n => {
        this.notifying = false;
        const text = n.status === 'SENT' ? `Correo enviado a ${n.recipient}`
          : n.status === 'SIMULATED' ? 'Aviso registrado como simulado (no hay servidor de correo configurado)'
          : `No se pudo enviar: ${n.error ?? 'error del servidor de correo'}`;
        this.snackBar.open(text, 'Cerrar', { duration: 5000 });
        this.loadNotifications(this.vehicle!.id);
      },
      error: err => {
        this.notifying = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo enviar el aviso'), 'Cerrar', { duration: 5000 });
      }
    });
  }

  /** Se abre la pestaña antes de la llamada para que el navegador no la bloquee. */
  notifyByWhatsapp(): void {
    if (!this.vehicle) return;
    const tab = window.open('', '_blank');
    this.notifying = true;
    this.notificationService.whatsapp(this.vehicle.id).subscribe({
      next: msg => {
        this.notifying = false;
        if (tab) {
          tab.location.href = msg.url;
        } else {
          window.location.href = msg.url;
        }
        this.loadNotifications(this.vehicle!.id);
      },
      error: err => {
        this.notifying = false;
        tab?.close();
        this.snackBar.open(apiErrorMessage(err, 'No se pudo preparar el mensaje'), 'Cerrar', { duration: 5000 });
      }
    });
  }

  private loadOwner(vehicle: Vehicle): void {
    this.owner = null;
    this.notifications = [];
    if (!vehicle.ownerId) return;
    this.customerService.getById(vehicle.ownerId).pipe(takeUntil(this.destroy$)).subscribe({
      next: c => this.owner = c,
      error: () => this.owner = null
    });
    this.loadNotifications(vehicle.id);
  }

  private loadNotifications(vehicleId: string): void {
    this.notificationService.getAll({ vehicleId }).pipe(takeUntil(this.destroy$))
      .subscribe({ next: list => this.notifications = list.slice(0, 5), error: () => {} });
  }

  private loadPredictions(vehicleId: string): void {
    this.predictionService.getAll(vehicleId)
      .pipe(takeUntil(this.destroy$))
      .subscribe(predictions => {
        this.predictions = [...predictions].sort((a, b) => a.daysRemaining - b.daysRemaining);
        this.worstPrediction = predictions.reduce<Prediction | null>(
          (worst, p) => (!worst || p.riskIndex > worst.riskIndex ? p : worst), null);
      });
  }

  private loadReadings(vehicleId: string): void {
    this.vehicleService.getMileage(vehicleId)
      .pipe(takeUntil(this.destroy$))
      .subscribe(readings => this.readings = [...readings].reverse());
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  private loadHistory(vehicleId: string): void {
    this.maintenanceService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe(records => {
        this.maintenanceHistory = records
          .filter(r => r.vehicleId === vehicleId)
          .sort((a, b) => (b.completedDate || b.plannedDate).localeCompare(a.completedDate || a.plannedDate));
        this.loading = false;
      });
  }

  statusLabel(status: string): string {
    const map: Record<string, string> = {
      ACTIVE: 'Activo',
      MAINTENANCE: 'En Mantenimiento',
      INACTIVE: 'Inactivo',
      PLANNED: 'Planificado',
      IN_PROGRESS: 'En Progreso',
      COMPLETED: 'Completado',
      OVERDUE: 'Vencido',
      CANCELLED: 'Cancelado'
    };
    return map[status] ?? status;
  }

  statusColor(status: string): 'primary' | 'accent' | 'warn' {
    const map: Record<string, 'primary' | 'accent' | 'warn'> = {
      ACTIVE: 'primary',
      MAINTENANCE: 'accent',
      INACTIVE: 'warn'
    };
    return map[status] ?? 'primary';
  }
}
