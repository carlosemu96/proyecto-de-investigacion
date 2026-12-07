import { Component, Inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { Customer } from '../../../core/models/customer.model';

/** Alta y edición de un cliente propietario */
@Component({
  selector: 'app-customer-form',
  standalone: true,
  imports: [
    CommonModule, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatButtonModule, MatIconModule, MatSlideToggleModule
  ],
  template: `
    <div class="p-4">
      <h2 mat-dialog-title>{{ data ? 'Editar cliente' : 'Nuevo cliente' }}</h2>
      <mat-dialog-content>
        <form [formGroup]="form" class="space-y-1 min-w-[320px] md:min-w-[520px]">
          <div class="grid grid-cols-1 md:grid-cols-3 gap-3">
            <mat-form-field class="md:col-span-2">
              <mat-label>Nombre o razón social</mat-label>
              <input matInput formControlName="name" maxlength="120" />
              <mat-error>Obligatorio</mat-error>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Tipo</mat-label>
              <mat-select formControlName="customerType">
                <mat-option value="NATURAL">Persona natural</mat-option>
                <mat-option value="COMPANY">Empresa</mat-option>
              </mat-select>
            </mat-form-field>
          </div>
          <div class="grid grid-cols-1 md:grid-cols-2 gap-3">
            <mat-form-field>
              <mat-label>{{ form.value.customerType === 'COMPANY' ? 'RIF' : 'Cédula' }}</mat-label>
              <input matInput formControlName="documentId" maxlength="20"
                     [placeholder]="form.value.customerType === 'COMPANY' ? 'J-40123456-7' : 'V-12345678'" />
            </mat-form-field>
            <mat-form-field *ngIf="form.value.customerType === 'COMPANY'">
              <mat-label>Persona de contacto</mat-label>
              <input matInput formControlName="contactName" maxlength="120" />
            </mat-form-field>
          </div>
          <div class="grid grid-cols-1 md:grid-cols-2 gap-3">
            <mat-form-field>
              <mat-label>Correo electrónico</mat-label>
              <input matInput type="email" formControlName="email" maxlength="120" />
              <mat-icon matSuffix>mail</mat-icon>
              <mat-error>Correo no válido</mat-error>
            </mat-form-field>
            <mat-form-field>
              <mat-label>Teléfono móvil (WhatsApp)</mat-label>
              <input matInput formControlName="phone" maxlength="20" placeholder="0414-1234567" />
              <mat-icon matSuffix>phone_iphone</mat-icon>
              <mat-hint>Se guarda en formato internacional (+58)</mat-hint>
              <mat-error>Solo números, guiones, espacios o +</mat-error>
            </mat-form-field>
          </div>
          <mat-form-field class="w-full">
            <mat-label>Dirección</mat-label>
            <input matInput formControlName="address" maxlength="250" />
          </mat-form-field>
          <div class="flex flex-wrap gap-6 py-2">
            <mat-slide-toggle formControlName="notifyEmail">Avisos por correo</mat-slide-toggle>
            <mat-slide-toggle formControlName="notifyWhatsapp">Avisos por WhatsApp</mat-slide-toggle>
          </div>
          <mat-form-field class="w-full">
            <mat-label>Observaciones</mat-label>
            <textarea matInput rows="2" formControlName="notes" maxlength="500"></textarea>
          </mat-form-field>
        </form>
      </mat-dialog-content>
      <mat-dialog-actions class="flex justify-end gap-2">
        <button mat-button (click)="dialogRef.close(null)">Cancelar</button>
        <button mat-raised-button color="primary" (click)="submit()" [disabled]="form.invalid">
          {{ data ? 'Actualizar' : 'Crear' }}
        </button>
      </mat-dialog-actions>
    </div>
  `
})
export class CustomerFormComponent {
  form: FormGroup;

  constructor(
    private fb: FormBuilder,
    public dialogRef: MatDialogRef<CustomerFormComponent, Partial<Customer> | null>,
    @Inject(MAT_DIALOG_DATA) public data: Customer | null
  ) {
    this.form = this.fb.group({
      name: [data?.name ?? '', [Validators.required, Validators.maxLength(120)]],
      customerType: [data?.customerType ?? 'NATURAL'],
      documentId: [data?.documentId ?? ''],
      contactName: [data?.contactName ?? ''],
      email: [data?.email ?? '', [Validators.email]],
      phone: [data?.phone ? '+' + data.phone : '', [Validators.pattern(/^[+\d\s().-]*$/)]],
      address: [data?.address ?? ''],
      notifyEmail: [data?.notifyEmail ?? true],
      notifyWhatsapp: [data?.notifyWhatsapp ?? true],
      notes: [data?.notes ?? '']
    });
  }

  submit(): void {
    if (this.form.invalid) return;
    const v = this.form.value;
    const clean = (value: string | null | undefined) => (value ?? '').trim() || null;
    this.dialogRef.close({
      name: v.name.trim(),
      customerType: v.customerType,
      documentId: clean(v.documentId),
      contactName: v.customerType === 'COMPANY' ? clean(v.contactName) : null,
      email: clean(v.email),
      phone: clean(v.phone),
      address: clean(v.address),
      notifyEmail: v.notifyEmail,
      notifyWhatsapp: v.notifyWhatsapp,
      notes: clean(v.notes)
    });
  }
}
