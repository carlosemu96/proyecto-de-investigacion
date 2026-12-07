import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatCardModule } from '@angular/material/card';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';

import { DemoDataService, DemoDataStatus } from '../../../core/services/demo-data.service';
import { ConfirmationDialogComponent } from '../../../shared/components/confirmation-dialog.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';

/** Carga y eliminación de los datos de prueba con todos los escenarios */
@Component({
  selector: 'app-demo-data-panel',
  standalone: true,
  imports: [CommonModule, MatCardModule, MatButtonModule, MatIconModule, MatProgressBarModule, MatDialogModule, MatSnackBarModule],
  template: `
    <mat-card>
      <mat-card-header>
        <mat-icon mat-card-avatar class="text-primary-600">science</mat-icon>
        <mat-card-title>Datos de prueba</mat-card-title>
        <mat-card-subtitle>12 vehículos, 9 clientes y 8 repuestos con 18 meses de historia que cubren todos los escenarios</mat-card-subtitle>
      </mat-card-header>
      <mat-progress-bar *ngIf="busy" mode="indeterminate"></mat-progress-bar>
      <mat-card-content class="p-4 space-y-4">
        <div class="flex flex-wrap items-center gap-3">
          <span class="text-sm px-3 py-1 rounded-full"
                [ngClass]="status?.loaded ? 'bg-green-100 text-green-800' : 'bg-gray-100 text-gray-700'">
            {{ status?.loaded ? 'Cargados: ' + status?.vehicles + ' vehículos, ' + (status?.customers ?? 0) + ' clientes y ' + status?.parts + ' repuestos' : 'No cargados' }}
          </span>
          <button mat-raised-button color="primary" (click)="load()" [disabled]="busy">
            <mat-icon>{{ status?.loaded ? 'restart_alt' : 'cloud_download' }}</mat-icon>
            {{ status?.loaded ? 'Regenerar datos de prueba' : 'Cargar datos de prueba' }}
          </button>
          <button mat-stroked-button color="warn" (click)="remove()" [disabled]="busy || !status?.loaded">
            <mat-icon>delete_sweep</mat-icon> Eliminar datos de prueba
          </button>
        </div>
        <p class="text-sm text-gray-600">
          Todo lo generado usa el prefijo <span class="font-mono">DEMO-</span> (patentes y SKU). Eliminar los datos de prueba
          borra solo esos registros con sus órdenes, alertas, predicciones y movimientos de kardex; los datos reales no se tocan.
        </p>
        <div class="overflow-x-auto" *ngIf="status?.scenarios?.length">
          <table class="w-full text-sm">
            <thead><tr class="text-left text-gray-500 border-b">
              <th class="py-2 pr-4">Patente</th><th class="py-2 pr-4">Vehículo</th><th class="py-2">Escenario</th>
            </tr></thead>
            <tbody>
              <tr *ngFor="let s of status?.scenarios" class="border-b last:border-0">
                <td class="py-2 pr-4 font-mono">{{ s.plate }}</td>
                <td class="py-2 pr-4 whitespace-nowrap">{{ s.vehicle }}</td>
                <td class="py-2 text-gray-700">{{ s.scenario }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="overflow-x-auto" *ngIf="status?.customerScenarios?.length">
          <p class="text-sm font-semibold text-gray-700 mb-1">Clientes propietarios</p>
          <table class="w-full text-sm">
            <thead><tr class="text-left text-gray-500 border-b">
              <th class="py-2 pr-4">Cliente</th><th class="py-2 pr-4">Vehículos</th><th class="py-2">Escenario de avisos</th>
            </tr></thead>
            <tbody>
              <tr *ngFor="let c of status?.customerScenarios" class="border-b last:border-0">
                <td class="py-2 pr-4 whitespace-nowrap">{{ c.name }}</td>
                <td class="py-2 pr-4 font-mono text-xs">{{ c.plates }}</td>
                <td class="py-2 text-gray-700">{{ c.scenario }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p class="text-xs text-gray-500">
          Al cargar se envían los avisos de mantenimiento a los clientes (en Docker llegan a Mailpit: http://localhost:8025).
          El inventario queda con repuestos en rojo, amarillo y verde para probar el semáforo y el EOQ.
        </p>
        <p class="text-xs text-gray-500">
          Inventario de prueba: compras a precios crecientes (costo promedio ponderado), consumos por orden, un repuesto con
          stock bajo, uno sin existencias, uno sin marca, devoluciones a proveedor, ajustes por conteo y una bujía sin movimientos.
        </p>
      </mat-card-content>
    </mat-card>
  `
})
export class DemoDataPanelComponent implements OnInit {
  status: DemoDataStatus | null = null;
  busy = false;

  constructor(private demoData: DemoDataService, private dialog: MatDialog, private snackBar: MatSnackBar) {}

  ngOnInit(): void {
    this.refresh();
  }

  refresh(): void {
    this.demoData.status().subscribe({ next: s => this.status = s, error: () => this.status = null });
  }

  load(): void {
    const run = () => {
      this.busy = true;
      this.demoData.load().subscribe({
        next: r => {
          this.busy = false;
          this.snackBar.open(`Datos de prueba generados: ${r['vehicles']} vehículos, ${r['maintenanceRecords']} órdenes, ${r['stockMovements']} movimientos`, 'Cerrar', { duration: 5000 });
          this.refresh();
        },
        error: err => {
          this.busy = false;
          this.snackBar.open(apiErrorMessage(err, 'No se pudieron generar los datos de prueba'), 'Cerrar', { duration: 5000 });
        }
      });
    };
    if (!this.status?.loaded) {
      run();
      return;
    }
    this.dialog.open(ConfirmationDialogComponent, {
      data: {
        title: 'Regenerar datos de prueba',
        message: 'Se eliminarán los registros DEMO- actuales (incluidos los cambios que haya hecho sobre ellos) y se generarán de nuevo.',
        confirmLabel: 'Regenerar'
      }
    }).afterClosed().subscribe((ok: boolean) => ok && run());
  }

  remove(): void {
    this.dialog.open(ConfirmationDialogComponent, {
      data: {
        title: 'Eliminar datos de prueba',
        message: '¿Eliminar todos los vehículos y repuestos DEMO- con su historial?',
        confirmLabel: 'Eliminar'
      }
    }).afterClosed().subscribe((ok: boolean) => {
      if (!ok) return;
      this.busy = true;
      this.demoData.remove().subscribe({
        next: () => {
          this.busy = false;
          this.snackBar.open('Datos de prueba eliminados', 'Cerrar', { duration: 3000 });
          this.refresh();
        },
        error: err => {
          this.busy = false;
          this.snackBar.open(apiErrorMessage(err, 'No se pudieron eliminar los datos de prueba'), 'Cerrar', { duration: 5000 });
        }
      });
    });
  }
}
