import { Component, Inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { MaintenancePlan } from '../../../core/models/prediction.model';

@Component({
  selector: 'app-plan-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatSlideToggleModule],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ data ? 'Editar Plan de Mantenimiento' : 'Nuevo Plan de Mantenimiento' }}</h2>
      <mat-dialog-content>
        <form [formGroup]="form" class="grid grid-cols-1 gap-4 mt-2">
          <mat-form-field class="w-full">
            <mat-label>Componente</mat-label>
            <input matInput formControlName="component" placeholder="Cambio de aceite y filtros" />
            <mat-error *ngIf="form.get('component')?.hasError('required')">El componente es obligatorio</mat-error>
          </mat-form-field>
          <mat-form-field class="w-full">
            <mat-label>Descripción</mat-label>
            <textarea matInput formControlName="description" rows="2"></textarea>
          </mat-form-field>
          <div class="grid grid-cols-2 gap-4">
            <mat-form-field class="w-full">
              <mat-label>Intervalo (km)</mat-label>
              <input matInput type="number" formControlName="intervalKm" />
              <mat-error>Ingrese un valor mayor que 0</mat-error>
            </mat-form-field>
            <mat-form-field class="w-full">
              <mat-label>Intervalo (días)</mat-label>
              <input matInput type="number" formControlName="intervalDays" />
              <mat-error>Ingrese un valor mayor que 0</mat-error>
            </mat-form-field>
          </div>
          <mat-slide-toggle formControlName="active">Plan activo (se usa en las predicciones)</mat-slide-toggle>
        </form>
      </mat-dialog-content>
      <mat-dialog-actions class="flex justify-end gap-2 mt-2">
        <button mat-button (click)="dialogRef.close(null)">Cancelar</button>
        <button mat-raised-button color="primary" (click)="submit()" [disabled]="form.invalid">
          {{ data ? 'Actualizar' : 'Crear' }}
        </button>
      </mat-dialog-actions>
    </div>
  `
})
export class PlanFormComponent implements OnInit {
  form!: FormGroup;

  constructor(
    private fb: FormBuilder,
    public dialogRef: MatDialogRef<PlanFormComponent>,
    @Inject(MAT_DIALOG_DATA) public data: MaintenancePlan | null
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      component: [this.data?.component ?? '', Validators.required],
      description: [this.data?.description ?? ''],
      intervalKm: [this.data?.intervalKm ?? 5000, [Validators.required, Validators.min(1)]],
      intervalDays: [this.data?.intervalDays ?? 180, [Validators.required, Validators.min(1)]],
      active: [this.data?.active ?? true]
    });
  }

  submit(): void {
    if (this.form.valid) {
      this.dialogRef.close({ ...this.form.value, id: this.data?.id });
    }
  }
}
