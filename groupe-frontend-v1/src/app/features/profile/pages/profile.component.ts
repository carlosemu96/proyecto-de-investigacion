import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { environment } from 'environments/environment';

import { KeycloakService } from '../../auth/keycloak.service';
import { PermissionService } from '../../../core/services/permission.service';
import { SparePartService } from '../../../core/services/spare-part.service';
import { NotificationService } from '../../../core/services/notification.service';
import { MaintenanceService } from '../../../core/services/maintenance.service';
import { VehicleService } from '../../../core/services/vehicle.service';
import { movementTypeOption } from '../../../core/models/stock-movement.model';

interface Permission {
  label: string;
  allowed: boolean;
}

interface ActivityItem {
  date: string;
  icon: string;
  color: string;
  title: string;
  detail: string;
  link?: unknown[];
}

const ROLE_INFO: Record<string, { label: string; description: string; color: string }> = {
  admin: { label: 'Administrador', description: 'Control total del sistema', color: 'bg-purple-100 text-purple-800' },
  manager: { label: 'Supervisor', description: 'Gestiona flota, clientes, inventario y avisos', color: 'bg-blue-100 text-blue-800' },
  mechanic: { label: 'Mecánico', description: 'Registra órdenes y kilometraje, atiende alertas', color: 'bg-orange-100 text-orange-800' },
  viewer: { label: 'Consulta', description: 'Solo lectura de indicadores y reportes', color: 'bg-gray-100 text-gray-800' }
};

/** Perfil del usuario autenticado: datos de Keycloak, rol, permisos y actividad real en el sistema */
@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [
    CommonModule, RouterModule, MatCardModule, MatIconModule, MatButtonModule, MatDividerModule,
    MatTooltipModule, MatProgressBarModule
  ],
  template: `
    <div class="space-y-6">
      <!-- Encabezado -->
      <div class="rounded-xl bg-gradient-to-r from-primary-600 to-primary-800 p-6 text-white shadow">
        <div class="flex flex-col md:flex-row md:items-center gap-6">
          <div class="h-20 w-20 shrink-0 rounded-full bg-white/20 ring-4 ring-white/30 flex items-center justify-center text-3xl font-bold">
            {{ initials }}
          </div>
          <div class="flex-1 min-w-0">
            <h1 class="text-2xl md:text-3xl font-bold truncate">{{ fullName || username }}</h1>
            <p class="opacity-90">&#64;{{ username }}{{ email ? ' · ' + email : '' }}</p>
            <div class="flex flex-wrap gap-2 mt-3">
              <span *ngFor="let r of roles" class="rounded-full bg-white/90 px-3 py-0.5 text-xs font-semibold" [ngClass]="r.color">
                {{ r.label }}
              </span>
              <span *ngIf="session.emailVerified" class="rounded-full bg-green-100 text-green-800 px-3 py-0.5 text-xs font-semibold">
                Correo verificado
              </span>
            </div>
          </div>
          <div class="flex flex-wrap gap-2">
            <button mat-raised-button class="!bg-white !text-primary-700" (click)="editAccount()" [disabled]="mock">
              <mat-icon>manage_accounts</mat-icon> Editar mis datos
            </button>
            <button mat-stroked-button class="!border-white/60 !text-white" (click)="changePassword()" [disabled]="mock">
              <mat-icon>password</mat-icon> Cambiar contraseña
            </button>
          </div>
        </div>
      </div>

      <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div class="lg:col-span-2 space-y-6">
          <!-- Datos de la cuenta -->
          <mat-card>
            <mat-card-header>
              <mat-icon mat-card-avatar class="text-primary-600">badge</mat-icon>
              <mat-card-title>Datos de la cuenta</mat-card-title>
              <mat-card-subtitle>Administrados en Keycloak (servidor de identidad)</mat-card-subtitle>
            </mat-card-header>
            <mat-card-content class="pt-4">
              <dl class="grid grid-cols-1 sm:grid-cols-2 gap-x-8 gap-y-3 text-sm">
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Nombre completo</dt><dd class="font-medium text-right">{{ fullName || '—' }}</dd>
                </div>
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Usuario</dt><dd class="font-medium font-mono">{{ username }}</dd>
                </div>
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Correo</dt><dd class="font-medium text-right break-all">{{ email || '—' }}</dd>
                </div>
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Rol</dt><dd class="font-medium">{{ roleLabel }}</dd>
                </div>
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Inicio de sesión</dt>
                  <dd class="font-medium">{{ session.issuedAt ? (session.issuedAt | date:'dd/MM/yyyy HH:mm') : '—' }}</dd>
                </div>
                <div class="flex justify-between gap-4 border-b pb-2">
                  <dt class="text-gray-500">Token vigente hasta</dt>
                  <dd class="font-medium" matTooltip="Se renueva automáticamente mientras use el sistema">
                    {{ session.expiresAt ? (session.expiresAt | date:'HH:mm') : '—' }}
                  </dd>
                </div>
              </dl>
              <p class="text-xs text-gray-500 mt-4">
                El nombre, el correo y la contraseña se cambian en la consola de cuenta de Keycloak. Los roles los asigna el
                administrador en <a routerLink="/users" class="text-primary-700 underline">Usuarios</a>.
              </p>
            </mat-card-content>
          </mat-card>

          <!-- Actividad -->
          <mat-card>
            <mat-card-header>
              <mat-icon mat-card-avatar class="text-primary-600">history</mat-icon>
              <mat-card-title>Mi actividad reciente</mat-card-title>
              <mat-card-subtitle>Movimientos de kardex, avisos a clientes, lecturas de kilometraje y órdenes a su nombre</mat-card-subtitle>
            </mat-card-header>
            <mat-progress-bar *ngIf="loadingActivity" mode="indeterminate"></mat-progress-bar>
            <mat-card-content class="pt-2">
              <div class="grid grid-cols-2 md:grid-cols-4 gap-3 mb-4">
                <div class="rounded-lg bg-gray-50 p-3" *ngFor="let s of stats">
                  <p class="text-xs text-gray-500 uppercase">{{ s.label }}</p>
                  <p class="text-2xl font-bold" [ngClass]="s.color">{{ s.value }}</p>
                </div>
              </div>
              <div *ngFor="let a of activity; let last = last" class="flex gap-3 py-2" [class.border-b]="!last">
                <mat-icon class="shrink-0" [ngClass]="a.color">{{ a.icon }}</mat-icon>
                <div class="min-w-0 flex-1">
                  <p class="text-sm font-medium">
                    <a *ngIf="a.link; else plainTitle" [routerLink]="a.link" class="hover:underline">{{ a.title }}</a>
                    <ng-template #plainTitle>{{ a.title }}</ng-template>
                  </p>
                  <p class="text-xs text-gray-500 truncate">{{ a.detail }}</p>
                </div>
                <span class="text-xs text-gray-400 whitespace-nowrap">{{ a.date | date:'dd/MM/yyyy' }}</span>
              </div>
              <p *ngIf="!loadingActivity && !activity.length" class="text-sm text-gray-500 py-4 text-center">
                Aún no hay actividad registrada con su usuario.
              </p>
            </mat-card-content>
          </mat-card>
        </div>

        <!-- Permisos -->
        <div class="space-y-6">
          <mat-card>
            <mat-card-header>
              <mat-icon mat-card-avatar class="text-primary-600">verified_user</mat-icon>
              <mat-card-title>Mis permisos</mat-card-title>
              <mat-card-subtitle>{{ roleLabel }}: {{ roleDescription }}</mat-card-subtitle>
            </mat-card-header>
            <mat-card-content class="pt-3">
              <ul class="space-y-2 text-sm">
                <li *ngFor="let p of permissions" class="flex items-start gap-2">
                  <mat-icon class="!text-lg shrink-0" [class.text-green-600]="p.allowed" [class.text-gray-300]="!p.allowed">
                    {{ p.allowed ? 'check_circle' : 'block' }}
                  </mat-icon>
                  <span [class.text-gray-400]="!p.allowed">{{ p.label }}</span>
                </li>
              </ul>
            </mat-card-content>
          </mat-card>

          <mat-card>
            <mat-card-header>
              <mat-icon mat-card-avatar class="text-primary-600">security</mat-icon>
              <mat-card-title>Seguridad</mat-card-title>
            </mat-card-header>
            <mat-card-content class="pt-3 space-y-2">
              <button mat-stroked-button class="w-full" (click)="changePassword()" [disabled]="mock">
                <mat-icon>password</mat-icon> Cambiar contraseña
              </button>
              <button mat-stroked-button class="w-full" (click)="editAccount()" [disabled]="mock">
                <mat-icon>open_in_new</mat-icon> Consola de mi cuenta
              </button>
              <button mat-stroked-button color="warn" class="w-full" (click)="logout()">
                <mat-icon>logout</mat-icon> Cerrar sesión
              </button>
              <p *ngIf="mock" class="text-xs text-amber-700">Modo sin backend: la cuenta de Keycloak no está disponible.</p>
            </mat-card-content>
          </mat-card>
        </div>
      </div>
    </div>
  `
})
export class ProfileComponent implements OnInit {
  mock = environment.useMockData;
  username = '';
  fullName = '';
  email = '';
  initials = '';
  roleLabel = '';
  roleDescription = '';
  roles: { label: string; color: string }[] = [];
  session: { issuedAt: Date | null; expiresAt: Date | null; emailVerified: boolean } =
    { issuedAt: null, expiresAt: null, emailVerified: false };
  permissions: Permission[] = [];
  activity: ActivityItem[] = [];
  stats: { label: string; value: number; color: string }[] = [];
  loadingActivity = false;

  constructor(
    private keycloak: KeycloakService,
    private permissionService: PermissionService,
    private sparePartService: SparePartService,
    private notificationService: NotificationService,
    private maintenanceService: MaintenanceService,
    private vehicleService: VehicleService
  ) {}

  ngOnInit(): void {
    this.username = this.mock ? 'admin' : this.keycloak.getUsername();
    this.fullName = this.mock ? 'Usuario de demostración' : this.keycloak.getFullName();
    this.email = this.mock ? 'admin@grupone.local' : this.keycloak.getEmail();
    this.session = this.mock ? this.session : this.keycloak.getSessionInfo();
    this.initials = (this.fullName || this.username).split(/\s+/).filter(Boolean).slice(0, 2)
      .map(w => w[0]?.toUpperCase()).join('') || '?';
    this.roleLabel = this.permissionService.roleLabel();
    const realmRoles = this.mock ? ['admin'] : this.keycloak.getRoles();
    this.roles = Object.keys(ROLE_INFO).filter(r => realmRoles.includes(r))
      .map(r => ({ label: ROLE_INFO[r].label, color: ROLE_INFO[r].color }));
    const main = Object.keys(ROLE_INFO).find(r => realmRoles.includes(r)) ?? 'viewer';
    this.roleDescription = ROLE_INFO[main].description;

    const operate = this.permissionService.canOperate();
    const manage = this.permissionService.canManage();
    const admin = this.permissionService.isAdmin();
    this.permissions = [
      { label: 'Ver panel, vehículos, clientes, inventario, predicciones y reportes', allowed: true },
      { label: 'Usar el asistente de IA', allowed: true },
      { label: 'Registrar órdenes de mantenimiento y kilometraje', allowed: operate },
      { label: 'Atender alertas y avisar al cliente (correo / WhatsApp)', allowed: operate },
      { label: 'Crear y editar vehículos, clientes y repuestos', allowed: manage },
      { label: 'Registrar compras, devoluciones y ajustes de kardex', allowed: manage },
      { label: 'Eliminar registros', allowed: admin },
      { label: 'Administrar usuarios, planes y parámetros del modelo y del EOQ', allowed: admin }
    ];
    this.loadActivity();
  }

  editAccount(): void {
    this.keycloak.openAccountConsole();
  }

  changePassword(): void {
    this.keycloak.changePassword();
  }

  logout(): void {
    this.keycloak.logout();
  }

  /** Actividad real del usuario en el sistema (cada fuente falla por separado sin romper la vista) */
  private loadActivity(): void {
    this.loadingActivity = true;
    const user = this.username.toLowerCase();
    const name = this.fullName.toLowerCase();
    forkJoin({
      movements: this.sparePartService.getMovements().pipe(catchError(() => of([]))),
      notifications: this.notificationService.getAll().pipe(catchError(() => of([]))),
      records: this.maintenanceService.getAll().pipe(catchError(() => of([]))),
      vehicles: this.vehicleService.getAll().pipe(catchError(() => of([])))
    }).subscribe(({ movements, notifications, records, vehicles }) => {
      const items: ActivityItem[] = [];
      const myMovements = movements.filter(m => (m.user ?? '').toLowerCase() === user);
      myMovements.forEach(m => items.push({
        date: m.date, icon: 'receipt_long', color: 'text-teal-600',
        title: `${movementTypeOption(m.type)?.label ?? m.type}: ${m.partName}`,
        detail: `${m.quantity} u. · saldo ${m.balanceQuantity}${m.reference ? ' · ' + m.reference : ''}`
      }));
      const myNotifications = notifications.filter(n => (n.requestedBy ?? '').toLowerCase() === user);
      myNotifications.forEach(n => items.push({
        date: n.createdAt, icon: n.channel === 'EMAIL' ? 'mail' : 'chat', color: 'text-green-600',
        title: `Aviso a ${n.customerName} (${n.plate})`, detail: n.components.join(', '),
        link: ['/vehicles', n.vehicleId]
      }));
      let readings = 0;
      vehicles.forEach(v => (v.mileageReadings ?? [])
        .filter(r => (r.registeredBy ?? '').toLowerCase() === user)
        .forEach(r => {
          readings++;
          items.push({
            date: r.date, icon: 'speed', color: 'text-blue-600',
            title: `Lectura de kilometraje: ${v.plate}`, detail: `${r.mileage.toLocaleString('es')} km`,
            link: ['/vehicles', v.id]
          });
        }));
      const myRecords = records.filter(r => {
        const mechanic = (r.mechanic ?? '').toLowerCase();
        return !!mechanic && (mechanic === user || (!!name && mechanic === name));
      });
      myRecords.forEach(r => items.push({
        date: r.completedDate ?? r.plannedDate, icon: 'build', color: 'text-orange-600',
        title: `Orden de mantenimiento (${r.status})`, detail: (r.components ?? []).join(', ') || r.notes || '',
        link: ['/maintenance']
      }));
      this.activity = items
        .filter(i => !!i.date)
        .sort((a, b) => String(b.date).localeCompare(String(a.date)))
        .slice(0, 10);
      this.stats = [
        { label: 'Movimientos kardex', value: myMovements.length, color: 'text-teal-700' },
        { label: 'Avisos a clientes', value: myNotifications.length, color: 'text-green-700' },
        { label: 'Lecturas de km', value: readings, color: 'text-blue-700' },
        { label: 'Órdenes a su nombre', value: myRecords.length, color: 'text-orange-700' }
      ];
      this.loadingActivity = false;
    });
  }
}
