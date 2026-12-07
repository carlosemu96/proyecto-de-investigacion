import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';

import { MaintenancePlanService } from '../../../core/services/maintenance-plan.service';
import { PredictionService } from '../../../core/services/prediction.service';
import { PermissionService } from '../../../core/services/permission.service';
import { MaintenancePlan } from '../../../core/models/prediction.model';
import { LoadingSpinnerComponent } from '../../../shared/components/loading-spinner.component';
import { EmptyStateComponent } from '../../../shared/components/empty-state.component';
import { ConfirmationDialogComponent } from '../../../shared/components/confirmation-dialog.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { PlanFormComponent } from './plan-form.component';

@Component({
  selector: 'app-maintenance-plans',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatDialogModule,
    MatSnackBarModule,
    MatTooltipModule,
    LoadingSpinnerComponent,
    EmptyStateComponent
  ],
  template: `
    <div class="space-y-6">

      <div class="flex justify-between items-center">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Planes de Mantenimiento</h1>
          <p class="text-gray-600">Intervalos recomendados por componente (km y días) que alimentan el modelo predictivo</p>
        </div>
        <button mat-raised-button color="primary" (click)="onAdd()" *ngIf="isAdmin">
          <mat-icon>add</mat-icon> Nuevo Plan
        </button>
      </div>

      <mat-card>
        <mat-card-content class="p-0 relative">
          <app-loading-spinner [loading]="loading" />
          <app-empty-state *ngIf="!loading && plans.length === 0" icon="event_repeat"
            message="No hay planes de mantenimiento." subMessage="Cree un plan por cada componente a controlar." />

          <table mat-table [dataSource]="plans" class="w-full" *ngIf="plans.length">
            <ng-container matColumnDef="component">
              <th mat-header-cell *matHeaderCellDef>Componente</th>
              <td mat-cell *matCellDef="let p">
                <div class="font-medium">{{ p.component }}</div>
                <div class="text-xs text-gray-500">{{ p.description }}</div>
              </td>
            </ng-container>
            <ng-container matColumnDef="intervalKm">
              <th mat-header-cell *matHeaderCellDef>Cada (km)</th>
              <td mat-cell *matCellDef="let p">{{ p.intervalKm | number }}</td>
            </ng-container>
            <ng-container matColumnDef="intervalDays">
              <th mat-header-cell *matHeaderCellDef>Cada (días)</th>
              <td mat-cell *matCellDef="let p">{{ p.intervalDays }}</td>
            </ng-container>
            <ng-container matColumnDef="active">
              <th mat-header-cell *matHeaderCellDef>Estado</th>
              <td mat-cell *matCellDef="let p">
                <span class="text-xs px-2 py-1 rounded-full" [ngClass]="p.active ? 'bg-green-100 text-green-800' : 'bg-gray-100 text-gray-600'">
                  {{ p.active ? 'Activo' : 'Inactivo' }}
                </span>
              </td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef>Acciones</th>
              <td mat-cell *matCellDef="let p">
                <ng-container *ngIf="isAdmin; else readOnly">
                  <button mat-icon-button matTooltip="Editar" (click)="onEdit(p)"><mat-icon>edit</mat-icon></button>
                  <button mat-icon-button matTooltip="Eliminar" (click)="onDelete(p)"><mat-icon>delete</mat-icon></button>
                </ng-container>
                <ng-template #readOnly><span class="text-xs text-gray-400">Solo lectura</span></ng-template>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"></tr>
          </table>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-header>
          <mat-icon mat-card-avatar class="text-purple-500">tune</mat-icon>
          <mat-card-title>Parámetros del Modelo Predictivo</mat-card-title>
          <mat-card-subtitle>Índice de riesgo IR = w₁·C + w₂·Ff, umbrales de clasificación y anticipación de alertas</mat-card-subtitle>
        </mat-card-header>
        <mat-card-content class="mt-4">
          <form [formGroup]="settingsForm" class="grid grid-cols-1 md:grid-cols-3 gap-4">
            <mat-form-field class="w-full">
              <mat-label>w₁ · peso del intervalo consumido (C)</mat-label>
              <input matInput type="number" step="0.05" formControlName="intervalWeight" />
            </mat-form-field>
            <mat-form-field class="w-full">
              <mat-label>w₂ · peso de la frecuencia de fallas (Ff)</mat-label>
              <input matInput type="number" step="0.05" formControlName="failureWeight" />
            </mat-form-field>
            <div class="text-xs text-gray-500 flex items-center">La suma de w₁ y w₂ no debe superar 1.</div>
            <mat-form-field class="w-full">
              <mat-label>Umbral de riesgo medio</mat-label>
              <input matInput type="number" step="0.05" formControlName="mediumThreshold" />
            </mat-form-field>
            <mat-form-field class="w-full">
              <mat-label>Umbral de riesgo alto</mat-label>
              <input matInput type="number" step="0.05" formControlName="highThreshold" />
            </mat-form-field>
            <div></div>
            <mat-form-field class="w-full">
              <mat-label>Alertar con (días) de anticipación</mat-label>
              <input matInput type="number" formControlName="upcomingDays" />
            </mat-form-field>
            <mat-form-field class="w-full">
              <mat-label>Alertar con (km) de anticipación</mat-label>
              <input matInput type="number" formControlName="upcomingKm" />
            </mat-form-field>
          </form>
        </mat-card-content>
        <mat-card-actions class="flex gap-2 p-4" *ngIf="isAdmin">
          <button mat-raised-button color="primary" (click)="saveSettings()" [disabled]="settingsForm.invalid || savingSettings">
            <mat-icon>save</mat-icon> Guardar y recalcular
          </button>
        </mat-card-actions>
      </mat-card>
    </div>
  `
})
export class MaintenancePlansComponent implements OnInit, OnDestroy {
  plans: MaintenancePlan[] = [];
  loading = false;
  savingSettings = false;
  isAdmin = false;
  columns = ['component', 'intervalKm', 'intervalDays', 'active', 'actions'];
  settingsForm: FormGroup;

  private destroy$ = new Subject<void>();

  constructor(
    private planService: MaintenancePlanService,
    private predictionService: PredictionService,
    private permissions: PermissionService,
    private dialog: MatDialog,
    private snackBar: MatSnackBar,
    fb: FormBuilder
  ) {
    const ratio = [Validators.required, Validators.min(0), Validators.max(1)];
    this.settingsForm = fb.group({
      intervalWeight: [0.7, ratio],
      failureWeight: [0.3, ratio],
      mediumThreshold: [0.6, ratio],
      highThreshold: [0.85, ratio],
      upcomingDays: [7, [Validators.required, Validators.min(0)]],
      upcomingKm: [500, [Validators.required, Validators.min(0)]]
    });
  }

  ngOnInit(): void {
    this.isAdmin = this.permissions.isAdmin();
    if (!this.isAdmin) this.settingsForm.disable();
    this.load();
    this.predictionService.getSettings()
      .pipe(takeUntil(this.destroy$))
      .subscribe(s => this.settingsForm.patchValue(s));
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.planService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: plans => { this.plans = [...plans]; this.loading = false; },
        error: err => { this.loading = false; this.toast(apiErrorMessage(err, 'Error al cargar los planes')); }
      });
  }

  onAdd(): void {
    this.dialog.open(PlanFormComponent, { width: '520px', data: null }).afterClosed()
      .subscribe((plan: MaintenancePlan | null) => {
        if (!plan) return;
        this.planService.create(plan).subscribe({
          next: () => { this.toast('Plan creado; predicciones recalculadas'); this.load(); },
          error: err => this.toast(apiErrorMessage(err, 'No se pudo crear el plan'))
        });
      });
  }

  onEdit(plan: MaintenancePlan): void {
    this.dialog.open(PlanFormComponent, { width: '520px', data: plan }).afterClosed()
      .subscribe((updated: MaintenancePlan | null) => {
        if (!updated) return;
        this.planService.update(plan.id, updated).subscribe({
          next: () => { this.toast('Plan actualizado; predicciones recalculadas'); this.load(); },
          error: err => this.toast(apiErrorMessage(err, 'No se pudo actualizar el plan'))
        });
      });
  }

  onDelete(plan: MaintenancePlan): void {
    this.dialog.open(ConfirmationDialogComponent, {
      data: { title: 'Eliminar Plan', message: `¿Eliminar el plan "${plan.component}"?`, confirmLabel: 'Eliminar' }
    }).afterClosed().subscribe((confirmed: boolean) => {
      if (!confirmed) return;
      this.planService.delete(plan.id).subscribe({
        next: () => { this.toast('Plan eliminado'); this.load(); },
        error: err => this.toast(apiErrorMessage(err, 'No se pudo eliminar el plan'))
      });
    });
  }

  saveSettings(): void {
    this.savingSettings = true;
    this.predictionService.updateSettings(this.settingsForm.getRawValue()).subscribe({
      next: () => { this.savingSettings = false; this.toast('Parámetros guardados; predicciones recalculadas'); },
      error: err => { this.savingSettings = false; this.toast(apiErrorMessage(err, 'No se pudieron guardar los parámetros')); }
    });
  }

  private toast(message: string): void {
    this.snackBar.open(message, 'Cerrar', { duration: 3500 });
  }
}
