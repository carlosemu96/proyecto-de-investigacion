import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import {
  CustomerNotification, NOTIFICATION_REASON_LABELS, NOTIFICATION_STATUS_LABELS, NotificationStatus
} from '../../../core/models/notification.model';
import { NotificationService } from '../../../core/services/notification.service';
import { PermissionService } from '../../../core/services/permission.service';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { addDays, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

/** Historial de avisos de mantenimiento enviados a los clientes */
@Component({
  selector: 'app-notification-list',
  standalone: true,
  imports: [
    CommonModule, FormsModule, RouterModule, MatCardModule, MatTableModule, MatButtonModule, MatIconModule,
    MatFormFieldModule, MatSelectModule, MatTooltipModule, MatSnackBarModule, MatProgressBarModule,
    DateRangeFilterComponent
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap justify-between items-center gap-3">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Avisos a clientes</h1>
          <p class="text-gray-600">Correos automáticos y mensajes de WhatsApp por mantenimiento próximo o vencido</p>
        </div>
        <div class="flex gap-2">
          <button mat-stroked-button routerLink="/customers"><mat-icon>groups</mat-icon> Clientes</button>
          <button mat-raised-button color="primary" (click)="runNow()" [disabled]="running" *ngIf="canManage">
            <mat-icon>send</mat-icon> Revisar y enviar ahora
          </button>
        </div>
      </div>

      <div class="rounded-lg border p-4 flex items-start gap-3"
           [ngClass]="mailConfigured ? 'border-green-200 bg-green-50' : 'border-amber-200 bg-amber-50'">
        <mat-icon [class.text-green-700]="mailConfigured" [class.text-amber-700]="!mailConfigured">
          {{ mailConfigured ? 'mark_email_read' : 'unsubscribe' }}
        </mat-icon>
        <div class="text-sm">
          <p class="font-semibold">{{ mailConfigured ? 'Servidor de correo configurado' : 'Sin servidor de correo' }}</p>
          <p *ngIf="mailConfigured">
            Los avisos se envían automáticamente cada día y cada vez que cambia el estado de un vehículo. Con Docker los correos
            quedan en la bandeja de prueba Mailpit: <a class="underline" href="http://localhost:8025" target="_blank">http://localhost:8025</a>.
          </p>
          <p *ngIf="!mailConfigured">
            Los avisos se registran como "simulados" (no salen del sistema). Configure SPRING_MAIL_HOST para enviarlos.
          </p>
          <p class="text-gray-600 mt-1">
            Un componente próximo se avisa una sola vez por ciclo; uno vencido se recuerda cada 7 días. Los vehículos inactivos no se notifican.
          </p>
        </div>
      </div>

      <mat-card>
        <mat-card-content class="p-4 grid grid-cols-1 md:grid-cols-4 gap-3 items-start">
          <app-date-range-filter class="md:col-span-2" [from]="from" [to]="to" [max]="today" [compact]="true"
                                 (rangeChange)="onRange($event)" />
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Canal</mat-label>
            <mat-select [(ngModel)]="channel" (ngModelChange)="load()">
              <mat-option value="">Todos</mat-option>
              <mat-option value="EMAIL">Correo</mat-option>
              <mat-option value="WHATSAPP">WhatsApp</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field subscriptSizing="dynamic">
            <mat-label>Estado</mat-label>
            <mat-select [(ngModel)]="status" (ngModelChange)="load()">
              <mat-option value="">Todos</mat-option>
              <mat-option *ngFor="let s of statuses" [value]="s">{{ statusLabel(s) }}</mat-option>
            </mat-select>
          </mat-form-field>
        </mat-card-content>
        <mat-progress-bar *ngIf="loading || running" mode="indeterminate"></mat-progress-bar>
      </mat-card>

      <mat-card>
        <div class="overflow-x-auto">
          <table mat-table [dataSource]="notifications" multiTemplateDataRows class="w-full">
            <ng-container matColumnDef="date">
              <th mat-header-cell *matHeaderCellDef>Fecha</th>
              <td mat-cell *matCellDef="let n" class="whitespace-nowrap">{{ n.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
            </ng-container>
            <ng-container matColumnDef="channel">
              <th mat-header-cell *matHeaderCellDef>Canal</th>
              <td mat-cell *matCellDef="let n">
                <mat-icon class="!text-lg" [class.text-blue-600]="n.channel === 'EMAIL'" [class.text-green-600]="n.channel === 'WHATSAPP'">
                  {{ n.channel === 'EMAIL' ? 'mail' : 'chat' }}
                </mat-icon>
              </td>
            </ng-container>
            <ng-container matColumnDef="customer">
              <th mat-header-cell *matHeaderCellDef>Cliente / destino</th>
              <td mat-cell *matCellDef="let n">
                <div class="font-medium">{{ n.customerName }}</div>
                <div class="text-xs text-gray-500">{{ n.recipient }}</div>
              </td>
            </ng-container>
            <ng-container matColumnDef="vehicle">
              <th mat-header-cell *matHeaderCellDef>Vehículo</th>
              <td mat-cell *matCellDef="let n">
                <a [routerLink]="['/vehicles', n.vehicleId]" class="font-mono text-primary-700 hover:underline">{{ n.plate }}</a>
                <div class="text-xs text-gray-500">{{ n.vehicleLabel }}</div>
              </td>
            </ng-container>
            <ng-container matColumnDef="reason">
              <th mat-header-cell *matHeaderCellDef>Motivo</th>
              <td mat-cell *matCellDef="let n">
                <span class="text-xs px-2 py-0.5 rounded-full"
                      [ngClass]="n.reason === 'UPCOMING' ? 'bg-amber-100 text-amber-800' : 'bg-red-100 text-red-800'">
                  {{ reasonLabel(n.reason) }}
                </span>
                <div class="text-xs text-gray-500 mt-1 max-w-[260px] truncate" [matTooltip]="n.components.join(', ')">
                  {{ n.components.join(', ') }}
                </div>
              </td>
            </ng-container>
            <ng-container matColumnDef="status">
              <th mat-header-cell *matHeaderCellDef>Estado</th>
              <td mat-cell *matCellDef="let n">
                <span class="text-xs px-2 py-0.5 rounded-full" [ngClass]="statusClass(n.status)" [matTooltip]="n.error || ''">
                  {{ statusLabel(n.status) }}
                </span>
                <div class="text-xs text-gray-500 mt-1">{{ n.automatic ? 'Automático' : 'Por ' + (n.requestedBy || 'usuario') }}</div>
              </td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef></th>
              <td mat-cell *matCellDef="let n" class="text-right whitespace-nowrap">
                <a mat-icon-button *ngIf="n.whatsappUrl" [href]="n.whatsappUrl" target="_blank" matTooltip="Abrir en WhatsApp">
                  <mat-icon>open_in_new</mat-icon>
                </a>
                <button mat-icon-button (click)="toggle(n)" [matTooltip]="expanded === n ? 'Ocultar mensaje' : 'Ver mensaje'">
                  <mat-icon>{{ expanded === n ? 'expand_less' : 'expand_more' }}</mat-icon>
                </button>
              </td>
            </ng-container>
            <ng-container matColumnDef="detail">
              <td mat-cell *matCellDef="let n" [attr.colspan]="columns.length" class="!p-0">
                <div *ngIf="expanded === n" class="bg-gray-50 px-6 py-4 text-sm">
                  <p *ngIf="n.subject" class="font-semibold mb-2">{{ n.subject }}</p>
                  <pre class="whitespace-pre-wrap font-sans text-gray-700">{{ n.body }}</pre>
                </div>
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns;"></tr>
            <tr mat-row *matRowDef="let row; columns: ['detail']" class="!h-0"></tr>
          </table>
          <p *ngIf="!loading && !notifications.length" class="text-center text-gray-500 py-8">
            No hay avisos en el periodo. Asigne propietarios a los vehículos en Clientes / Vehículos.
          </p>
        </div>
      </mat-card>
    </div>
  `
})
export class NotificationListComponent implements OnInit {
  notifications: CustomerNotification[] = [];
  loading = false;
  running = false;
  mailConfigured = false;
  canManage: boolean;
  expanded: CustomerNotification | null = null;
  channel = '';
  status = '';
  statuses: NotificationStatus[] = ['SENT', 'SIMULATED', 'FAILED', 'MANUAL'];
  today = startOfToday();
  from = toIsoDate(addDays(startOfToday(), -29));
  to = toIsoDate(startOfToday());
  columns = ['date', 'channel', 'customer', 'vehicle', 'reason', 'status', 'actions'];

  constructor(private notificationService: NotificationService, private snackBar: MatSnackBar,
              permissions: PermissionService) {
    this.canManage = permissions.canManage();
  }

  ngOnInit(): void {
    this.notificationService.status().subscribe({ next: s => this.mailConfigured = s.mailConfigured, error: () => {} });
    this.load();
  }

  onRange(range: DateRangeValue): void {
    this.from = range.from;
    this.to = range.to;
    this.load();
  }

  load(): void {
    this.loading = true;
    this.notificationService.getAll({ from: this.from, to: this.to, channel: this.channel, status: this.status })
      .subscribe({
        next: list => { this.notifications = list; this.loading = false; },
        error: err => {
          this.loading = false;
          this.snackBar.open(apiErrorMessage(err, 'No se pudieron cargar los avisos'), 'Cerrar', { duration: 4000 });
        }
      });
  }

  runNow(): void {
    this.running = true;
    this.notificationService.run().subscribe({
      next: r => {
        this.running = false;
        const total = r.sent + r.simulated;
        this.snackBar.open(total || r.failed
          ? `Avisos: ${r.sent} enviados, ${r.simulated} simulados, ${r.failed} fallidos${r.skippedNoContact ? `, ${r.skippedNoContact} sin correo` : ''}`
          : 'No hay avisos nuevos pendientes', 'Cerrar', { duration: 5000 });
        this.load();
      },
      error: err => {
        this.running = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo ejecutar la revisión'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  toggle(n: CustomerNotification): void {
    this.expanded = this.expanded === n ? null : n;
  }

  statusLabel(status: NotificationStatus): string {
    return NOTIFICATION_STATUS_LABELS[status] ?? status;
  }

  reasonLabel(reason: string): string {
    return NOTIFICATION_REASON_LABELS[reason] ?? reason;
  }

  statusClass(status: NotificationStatus): string {
    return status === 'SENT' ? 'bg-green-100 text-green-800'
      : status === 'FAILED' ? 'bg-red-100 text-red-800'
      : status === 'MANUAL' ? 'bg-emerald-100 text-emerald-800'
      : 'bg-gray-100 text-gray-700';
  }
}
