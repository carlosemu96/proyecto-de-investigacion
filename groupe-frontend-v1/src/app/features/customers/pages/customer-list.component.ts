import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { forkJoin } from 'rxjs';

import { Customer, formatPhone } from '../../../core/models/customer.model';
import { Vehicle } from '../../../core/models/vehicle.model';
import { CustomerService } from '../../../core/services/customer.service';
import { VehicleService } from '../../../core/services/vehicle.service';
import { PermissionService } from '../../../core/services/permission.service';
import { ConfirmationDialogComponent } from '../../../shared/components/confirmation-dialog.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { CustomerFormComponent } from './customer-form.component';

interface CustomerRow {
  customer: Customer;
  vehicles: Vehicle[];
}

/** Clientes propietarios con sus vehículos y preferencias de aviso */
@Component({
  selector: 'app-customer-list',
  standalone: true,
  imports: [
    CommonModule, FormsModule, RouterModule, MatCardModule, MatTableModule, MatButtonModule, MatIconModule,
    MatFormFieldModule, MatInputModule, MatTooltipModule, MatDialogModule, MatSnackBarModule, MatProgressBarModule
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap justify-between items-center gap-3">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Clientes</h1>
          <p class="text-gray-600">Propietarios de los vehículos; reciben los avisos de mantenimiento próximo o vencido</p>
        </div>
        <div class="flex gap-2">
          <button mat-stroked-button routerLink="/notifications">
            <mat-icon>notifications_active</mat-icon> Avisos enviados
          </button>
          <button mat-raised-button color="primary" (click)="onAdd()" *ngIf="canManage">
            <mat-icon>person_add</mat-icon> Nuevo cliente
          </button>
        </div>
      </div>

      <mat-card>
        <mat-card-content class="p-4 flex flex-wrap gap-4 items-center">
          <mat-form-field class="w-full md:w-96" subscriptSizing="dynamic">
            <mat-label>Buscar</mat-label>
            <input matInput [(ngModel)]="search" (ngModelChange)="applyFilter()" placeholder="Nombre, cédula/RIF, correo…" />
            <mat-icon matSuffix>search</mat-icon>
          </mat-form-field>
          <span class="text-sm text-gray-600">{{ filtered.length }} clientes · {{ vehiclesWithOwner }} vehículos con propietario ·
            {{ vehiclesWithoutOwner }} sin propietario</span>
        </mat-card-content>
        <mat-progress-bar *ngIf="loading" mode="indeterminate"></mat-progress-bar>
      </mat-card>

      <mat-card>
        <div class="overflow-x-auto">
          <table mat-table [dataSource]="filtered" class="w-full">
            <ng-container matColumnDef="name">
              <th mat-header-cell *matHeaderCellDef>Cliente</th>
              <td mat-cell *matCellDef="let r">
                <div class="font-medium flex items-center gap-1">
                  <mat-icon class="!text-base text-gray-400">{{ r.customer.customerType === 'COMPANY' ? 'business' : 'person' }}</mat-icon>
                  {{ r.customer.name }}
                </div>
                <div class="text-xs text-gray-500">
                  {{ r.customer.documentId || 'Sin documento' }}{{ r.customer.contactName ? ' · Contacto: ' + r.customer.contactName : '' }}
                </div>
              </td>
            </ng-container>
            <ng-container matColumnDef="contact">
              <th mat-header-cell *matHeaderCellDef>Contacto</th>
              <td mat-cell *matCellDef="let r" class="text-sm">
                <div *ngIf="r.customer.email" class="flex items-center gap-1">
                  <mat-icon class="!text-base text-gray-400">mail</mat-icon>
                  <a class="text-primary-700 hover:underline" [href]="'mailto:' + r.customer.email">{{ r.customer.email }}</a>
                </div>
                <div *ngIf="r.customer.phone" class="flex items-center gap-1">
                  <mat-icon class="!text-base text-gray-400">phone_iphone</mat-icon>{{ phone(r.customer.phone) }}
                </div>
                <span *ngIf="!r.customer.email && !r.customer.phone" class="text-amber-700 text-xs">Sin datos de contacto</span>
              </td>
            </ng-container>
            <ng-container matColumnDef="notify">
              <th mat-header-cell *matHeaderCellDef>Avisos</th>
              <td mat-cell *matCellDef="let r">
                <mat-icon class="!text-lg" [class.text-green-600]="emailOn(r.customer)" [class.text-gray-300]="!emailOn(r.customer)"
                          [matTooltip]="emailOn(r.customer) ? 'Recibe avisos por correo' : 'Sin aviso por correo'">mail</mat-icon>
                <mat-icon class="!text-lg ml-1" [class.text-green-600]="whatsappOn(r.customer)" [class.text-gray-300]="!whatsappOn(r.customer)"
                          [matTooltip]="whatsappOn(r.customer) ? 'Se le puede escribir por WhatsApp' : 'Sin WhatsApp'">chat</mat-icon>
              </td>
            </ng-container>
            <ng-container matColumnDef="vehicles">
              <th mat-header-cell *matHeaderCellDef>Vehículos</th>
              <td mat-cell *matCellDef="let r">
                <div class="flex flex-wrap gap-1">
                  <a *ngFor="let v of r.vehicles" [routerLink]="['/vehicles', v.id]"
                     class="text-xs font-mono px-2 py-0.5 rounded bg-gray-100 hover:bg-primary-50"
                     [matTooltip]="v.brand + ' ' + v.model">{{ v.plate }}</a>
                  <span *ngIf="!r.vehicles.length" class="text-xs text-gray-400">Ninguno</span>
                </div>
              </td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef></th>
              <td mat-cell *matCellDef="let r" class="whitespace-nowrap text-right">
                <button mat-icon-button matTooltip="Editar" (click)="onEdit(r.customer)" *ngIf="canManage"><mat-icon>edit</mat-icon></button>
                <button mat-icon-button matTooltip="Eliminar" color="warn" (click)="onDelete(r)" *ngIf="canDelete"><mat-icon>delete</mat-icon></button>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"></tr>
          </table>
          <p *ngIf="!loading && !filtered.length" class="text-center text-gray-500 py-8">
            No hay clientes{{ search ? ' que coincidan con la búsqueda' : '' }}.
          </p>
        </div>
      </mat-card>
    </div>
  `
})
export class CustomerListComponent implements OnInit {
  rows: CustomerRow[] = [];
  filtered: CustomerRow[] = [];
  search = '';
  loading = false;
  vehiclesWithOwner = 0;
  vehiclesWithoutOwner = 0;
  columns = ['name', 'contact', 'notify', 'vehicles', 'actions'];
  canManage: boolean;
  canDelete: boolean;

  constructor(
    private customerService: CustomerService,
    private vehicleService: VehicleService,
    private dialog: MatDialog,
    private snackBar: MatSnackBar,
    permissions: PermissionService
  ) {
    this.canManage = permissions.canManage();
    this.canDelete = permissions.canDelete();
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    forkJoin({ customers: this.customerService.getAll(), vehicles: this.vehicleService.getAll() }).subscribe({
      next: ({ customers, vehicles }) => {
        this.rows = customers.map(c => ({ customer: c, vehicles: vehicles.filter(v => v.ownerId === c.id) }));
        this.vehiclesWithOwner = vehicles.filter(v => !!v.ownerId).length;
        this.vehiclesWithoutOwner = vehicles.length - this.vehiclesWithOwner;
        this.applyFilter();
        this.loading = false;
      },
      error: err => {
        this.loading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudieron cargar los clientes'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  applyFilter(): void {
    const q = this.search.trim().toLowerCase();
    this.filtered = this.rows.filter(r => !q
      || r.customer.name.toLowerCase().includes(q)
      || (r.customer.documentId ?? '').toLowerCase().includes(q)
      || (r.customer.email ?? '').toLowerCase().includes(q)
      || (r.customer.phone ?? '').includes(q)
      || r.vehicles.some(v => v.plate.toLowerCase().includes(q)));
  }

  phone(value: string): string {
    return formatPhone(value);
  }

  emailOn(c: Customer): boolean {
    return c.notifyEmail && !!c.email;
  }

  whatsappOn(c: Customer): boolean {
    return c.notifyWhatsapp && !!c.phone;
  }

  onAdd(): void {
    this.dialog.open(CustomerFormComponent, { data: null, width: '640px' }).afterClosed().subscribe(value => {
      if (!value) return;
      this.customerService.create(value).subscribe({
        next: () => { this.snackBar.open('Cliente registrado', 'Cerrar', { duration: 2500 }); this.load(); },
        error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo registrar el cliente'), 'Cerrar', { duration: 5000 })
      });
    });
  }

  onEdit(customer: Customer): void {
    this.dialog.open(CustomerFormComponent, { data: customer, width: '640px' }).afterClosed().subscribe(value => {
      if (!value) return;
      this.customerService.update(customer.id, value).subscribe({
        next: () => { this.snackBar.open('Cliente actualizado', 'Cerrar', { duration: 2500 }); this.load(); },
        error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo actualizar el cliente'), 'Cerrar', { duration: 5000 })
      });
    });
  }

  onDelete(row: CustomerRow): void {
    if (row.vehicles.length) {
      this.snackBar.open(`${row.customer.name} tiene ${row.vehicles.length} vehículo(s). Reasígnelos antes de eliminarlo.`,
        'Cerrar', { duration: 5000 });
      return;
    }
    this.dialog.open(ConfirmationDialogComponent, {
      data: { title: 'Eliminar cliente', message: `¿Eliminar a ${row.customer.name}?`, confirmLabel: 'Eliminar' }
    }).afterClosed().subscribe((ok: boolean) => {
      if (!ok) return;
      this.customerService.delete(row.customer.id).subscribe({
        next: () => { this.snackBar.open('Cliente eliminado', 'Cerrar', { duration: 2500 }); this.load(); },
        error: err => this.snackBar.open(apiErrorMessage(err, 'No se pudo eliminar el cliente'), 'Cerrar', { duration: 5000 })
      });
    });
  }
}
