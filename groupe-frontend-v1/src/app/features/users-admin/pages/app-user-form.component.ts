import { Component, Inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { AppUser, ROLE_LABELS } from '../../../core/models/app-user.model';

@Component({
  selector: 'app-app-user-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatSlideToggleModule],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ data ? 'Editar Usuario' : 'Nuevo Usuario' }}</h2>
      <mat-dialog-content>
        <form [formGroup]="form" class="grid grid-cols-1 gap-4 mt-2">
          <mat-form-field class="w-full">
            <mat-label>Usuario</mat-label>
            <input matInput formControlName="username" autocomplete="off" />
            <mat-error>Mínimo 3 caracteres</mat-error>
          </mat-form-field>
          <div class="grid grid-cols-2 gap-4">
            <mat-form-field class="w-full">
              <mat-label>Nombre</mat-label>
              <input matInput formControlName="firstName" />
            </mat-form-field>
            <mat-form-field class="w-full">
              <mat-label>Apellido</mat-label>
              <input matInput formControlName="lastName" />
            </mat-form-field>
          </div>
          <mat-form-field class="w-full">
            <mat-label>Correo electrónico</mat-label>
            <input matInput type="email" formControlName="email" />
            <mat-error>Correo no válido</mat-error>
          </mat-form-field>
          <mat-form-field class="w-full">
            <mat-label>Rol</mat-label>
            <mat-select formControlName="role">
              <mat-option *ngFor="let r of roles" [value]="r">{{ roleLabels[r] }}</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field class="w-full">
            <mat-label>{{ data ? 'Nueva contraseña (opcional)' : 'Contraseña' }}</mat-label>
            <input matInput type="password" formControlName="password" autocomplete="new-password" />
            <mat-error>Mínimo 8 caracteres</mat-error>
          </mat-form-field>
          <mat-slide-toggle formControlName="enabled">Usuario habilitado</mat-slide-toggle>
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
export class AppUserFormComponent implements OnInit {
  form!: FormGroup;
  roles = ['admin', 'manager', 'mechanic', 'viewer'];
  roleLabels = ROLE_LABELS;

  constructor(
    private fb: FormBuilder,
    public dialogRef: MatDialogRef<AppUserFormComponent>,
    @Inject(MAT_DIALOG_DATA) public data: AppUser | null
  ) {}

  ngOnInit(): void {
    this.form = this.fb.group({
      username: [{ value: this.data?.username ?? '', disabled: !!this.data }, [Validators.required, Validators.minLength(3)]],
      firstName: [this.data?.firstName ?? ''],
      lastName: [this.data?.lastName ?? ''],
      email: [this.data?.email ?? '', Validators.email],
      role: [this.data?.role || 'viewer', Validators.required],
      password: ['', this.data ? [Validators.minLength(8)] : [Validators.required, Validators.minLength(8)]],
      enabled: [this.data?.enabled ?? true]
    });
  }

  submit(): void {
    if (this.form.invalid) return;
    const value = this.form.getRawValue();
    if (!value.password) delete value.password;
    this.dialogRef.close(value);
  }
}
