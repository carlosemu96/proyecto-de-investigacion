import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';

import { AppUserService } from '../../../core/services/app-user.service';
import { AppUser, AppUserRequest, ROLE_LABELS } from '../../../core/models/app-user.model';
import { LoadingSpinnerComponent } from '../../../shared/components/loading-spinner.component';
import { EmptyStateComponent } from '../../../shared/components/empty-state.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { AppUserFormComponent } from './app-user-form.component';

/** Gestión de usuarios y roles (HU-02), solo para administradores */
@Component({
  selector: 'app-users-admin',
  standalone: true,
  imports: [
    CommonModule,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatDialogModule,
    MatSnackBarModule,
    MatSlideToggleModule,
    MatTooltipModule,
    LoadingSpinnerComponent,
    EmptyStateComponent
  ],
  template: `
    <div class="space-y-6">
      <div class="flex justify-between items-center">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Usuarios y Roles</h1>
          <p class="text-gray-600">Administre el acceso al panel: Administrador, Supervisor, Mecánico o Consulta</p>
        </div>
        <button mat-raised-button color="primary" (click)="onAdd()">
          <mat-icon>person_add</mat-icon> Nuevo Usuario
        </button>
      </div>

      <mat-card *ngIf="errorMessage">
        <mat-card-content class="p-4 flex gap-3 items-start">
          <mat-icon class="text-yellow-600">info</mat-icon>
          <div class="text-sm text-gray-700">{{ errorMessage }}</div>
        </mat-card-content>
      </mat-card>

      <mat-card>
        <mat-card-content class="p-0 relative">
          <app-loading-spinner [loading]="loading" />
          <app-empty-state *ngIf="!loading && users.length === 0" icon="group" message="No hay usuarios para mostrar." />

          <table mat-table [dataSource]="users" class="w-full" *ngIf="users.length">
            <ng-container matColumnDef="username">
              <th mat-header-cell *matHeaderCellDef>Usuario</th>
              <td mat-cell *matCellDef="let u">
                <div class="font-medium">{{ u.username }}</div>
                <div class="text-xs text-gray-500">{{ u.firstName }} {{ u.lastName }}</div>
              </td>
            </ng-container>
            <ng-container matColumnDef="email">
              <th mat-header-cell *matHeaderCellDef>Correo</th>
              <td mat-cell *matCellDef="let u" class="text-sm">{{ u.email }}</td>
            </ng-container>
            <ng-container matColumnDef="role">
              <th mat-header-cell *matHeaderCellDef>Rol</th>
              <td mat-cell *matCellDef="let u">
                <span class="text-xs px-2 py-1 rounded-full bg-primary-50 text-primary-700">{{ roleLabels[u.role] || 'Sin rol' }}</span>
              </td>
            </ng-container>
            <ng-container matColumnDef="enabled">
              <th mat-header-cell *matHeaderCellDef>Habilitado</th>
              <td mat-cell *matCellDef="let u">
                <mat-slide-toggle [checked]="u.enabled" (change)="toggle(u, $event.checked)"></mat-slide-toggle>
              </td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef>Acciones</th>
              <td mat-cell *matCellDef="let u">
                <button mat-icon-button matTooltip="Editar" (click)="onEdit(u)"><mat-icon>edit</mat-icon></button>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"></tr>
          </table>
        </mat-card-content>
      </mat-card>
    </div>
  `
})
export class UsersAdminComponent implements OnInit, OnDestroy {
  users: AppUser[] = [];
  loading = false;
  errorMessage = '';
  roleLabels = ROLE_LABELS;
  columns = ['username', 'email', 'role', 'enabled', 'actions'];

  private destroy$ = new Subject<void>();

  constructor(private userService: AppUserService, private dialog: MatDialog, private snackBar: MatSnackBar) {}

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.userService.getAll()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: users => { this.users = [...users]; this.loading = false; this.errorMessage = ''; },
        error: err => {
          this.loading = false;
          this.errorMessage = apiErrorMessage(err, 'No fue posible cargar los usuarios desde Keycloak.');
        }
      });
  }

  onAdd(): void {
    this.dialog.open(AppUserFormComponent, { width: '520px', data: null }).afterClosed()
      .subscribe((value: AppUserRequest | null) => {
        if (!value) return;
        this.userService.create(value).subscribe({
          next: () => { this.toast('Usuario creado'); this.load(); },
          error: err => this.toast(apiErrorMessage(err, 'No se pudo crear el usuario'))
        });
      });
  }

  onEdit(user: AppUser): void {
    this.dialog.open(AppUserFormComponent, { width: '520px', data: user }).afterClosed()
      .subscribe((value: AppUserRequest | null) => {
        if (!value) return;
        this.userService.update(user.id, { ...value, username: user.username }).subscribe({
          next: () => { this.toast('Usuario actualizado'); this.load(); },
          error: err => this.toast(apiErrorMessage(err, 'No se pudo actualizar el usuario'))
        });
      });
  }

  toggle(user: AppUser, enabled: boolean): void {
    this.userService.setEnabled(user.id, enabled).subscribe({
      next: () => this.toast(enabled ? 'Usuario habilitado' : 'Usuario deshabilitado'),
      error: err => { this.toast(apiErrorMessage(err, 'No se pudo cambiar el estado')); this.load(); }
    });
  }

  private toast(message: string): void {
    this.snackBar.open(message, 'Cerrar', { duration: 3500 });
  }
}
