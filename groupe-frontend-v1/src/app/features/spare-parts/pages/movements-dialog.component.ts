import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MatDialogModule } from '@angular/material/dialog';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { MOVEMENT_TYPES, StockMovement, movementTypeOption } from '../../../core/models/stock-movement.model';
import { SparePartService } from '../../../core/services/spare-part.service';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { addDays, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

/** Bitácora de entradas y salidas de todos los repuestos */
@Component({
  selector: 'app-movements-dialog',
  standalone: true,
  imports: [
    CommonModule, FormsModule, MatDialogModule, MatTableModule, MatButtonModule, MatIconModule,
    MatFormFieldModule, MatInputModule, MatSelectModule, MatTooltipModule, MatProgressBarModule,
    DateRangeFilterComponent
  ],
  template: `
    <div class="flex items-start justify-between px-6 pt-5">
      <div>
        <h2 class="text-xl font-bold text-gray-900 flex items-center gap-2">
          <mat-icon class="text-primary-600">receipt_long</mat-icon> Movimientos de inventario
        </h2>
        <p class="text-sm text-gray-500">Entradas y salidas de todos los repuestos, del más reciente al más antiguo</p>
      </div>
      <button mat-icon-button mat-dialog-close matTooltip="Cerrar"><mat-icon>close</mat-icon></button>
    </div>
    <mat-dialog-content class="!pt-2">
      <div class="grid grid-cols-1 md:grid-cols-3 gap-3 items-start">
        <app-date-range-filter class="md:col-span-2" [from]="from" [to]="to" [max]="today" [compact]="true"
                               (rangeChange)="onRange($event)" />
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Tipo</mat-label>
          <mat-select [(ngModel)]="type" (ngModelChange)="load()">
            <mat-option value="">Todos</mat-option>
            <mat-option *ngFor="let t of types" [value]="t.code">{{ t.label }}</mat-option>
          </mat-select>
        </mat-form-field>
      </div>
      <div class="flex gap-6 text-sm my-2">
        <span class="text-green-700">Entradas: <strong>{{ totalIn }}</strong> u. ({{ valueIn | currency }})</span>
        <span class="text-red-700">Salidas: <strong>{{ totalOut }}</strong> u. ({{ valueOut | currency }})</span>
        <span class="text-gray-500">{{ movements.length }} movimientos</span>
      </div>
      <mat-progress-bar *ngIf="loading" mode="indeterminate"></mat-progress-bar>
      <div class="overflow-x-auto border rounded-lg max-h-[60vh]">
        <table mat-table [dataSource]="movements" class="w-full text-sm">
          <ng-container matColumnDef="date">
            <th mat-header-cell *matHeaderCellDef>Fecha</th>
            <td mat-cell *matCellDef="let m">{{ m.date | date:'dd/MM/yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="part">
            <th mat-header-cell *matHeaderCellDef>Repuesto</th>
            <td mat-cell *matCellDef="let m"><span class="font-mono text-xs">{{ m.sku }}</span> {{ m.partName }}</td>
          </ng-container>
          <ng-container matColumnDef="type">
            <th mat-header-cell *matHeaderCellDef>Movimiento</th>
            <td mat-cell *matCellDef="let m">
              <span class="text-xs px-2 py-0.5 rounded-full"
                    [ngClass]="inbound(m) ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'">{{ label(m.type) }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="qty">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Cantidad</th>
            <td mat-cell *matCellDef="let m" class="text-right" [class.text-green-700]="inbound(m)" [class.text-red-700]="!inbound(m)">
              {{ inbound(m) ? '+' : '-' }}{{ m.quantity }}
            </td>
          </ng-container>
          <ng-container matColumnDef="total">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Costo total</th>
            <td mat-cell *matCellDef="let m" class="text-right">{{ m.totalCost | currency }}</td>
          </ng-container>
          <ng-container matColumnDef="balance">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Saldo</th>
            <td mat-cell *matCellDef="let m" class="text-right font-semibold">{{ m.balanceQuantity }}</td>
          </ng-container>
          <ng-container matColumnDef="detail">
            <th mat-header-cell *matHeaderCellDef>Detalle</th>
            <td mat-cell *matCellDef="let m" class="max-w-[220px] truncate" [matTooltip]="detail(m)">{{ detail(m) || '—' }}</td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns; sticky: true"></tr>
          <tr mat-row *matRowDef="let row; columns: columns;"></tr>
        </table>
        <p *ngIf="!loading && !movements.length" class="text-center text-gray-500 py-6">Sin movimientos en el periodo.</p>
      </div>
    </mat-dialog-content>
  `
})
export class MovementsDialogComponent implements OnInit {
  movements: StockMovement[] = [];
  loading = false;
  types = MOVEMENT_TYPES;
  type = '';
  today = startOfToday();
  from = toIsoDate(addDays(startOfToday(), -29));
  to = toIsoDate(startOfToday());
  columns = ['date', 'part', 'type', 'qty', 'total', 'balance', 'detail'];
  totalIn = 0;
  totalOut = 0;
  valueIn = 0;
  valueOut = 0;

  constructor(private sparePartService: SparePartService) {}

  ngOnInit(): void {
    this.load();
  }

  onRange(range: DateRangeValue): void {
    this.from = range.from;
    this.to = range.to;
    this.load();
  }

  load(): void {
    this.loading = true;
    this.sparePartService.getMovements({ from: this.from, to: this.to, type: this.type }).subscribe({
      next: list => {
        this.movements = list;
        const ins = list.filter(m => this.inbound(m));
        const outs = list.filter(m => !this.inbound(m));
        this.totalIn = ins.reduce((a, m) => a + m.quantity, 0);
        this.totalOut = outs.reduce((a, m) => a + m.quantity, 0);
        this.valueIn = ins.reduce((a, m) => a + m.totalCost, 0);
        this.valueOut = outs.reduce((a, m) => a + m.totalCost, 0);
        this.loading = false;
      },
      error: () => this.loading = false
    });
  }

  inbound(m: StockMovement): boolean {
    return movementTypeOption(m.type)?.inbound ?? true;
  }

  label(type: string): string {
    return movementTypeOption(type)?.label ?? type;
  }

  detail(m: StockMovement): string {
    return [m.reference, m.supplier, m.notes].filter(v => !!v).join(' · ');
  }
}
