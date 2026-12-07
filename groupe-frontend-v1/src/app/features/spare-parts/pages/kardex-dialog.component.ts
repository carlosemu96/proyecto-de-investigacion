import { Component, Inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatDialogModule, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { SparePart, categoryLabel } from '../../../core/models/spare-part.model';
import {
  KardexResponse, MOVEMENT_TYPES, MovementType, StockMovement, movementTypeOption
} from '../../../core/models/stock-movement.model';
import { SparePartService } from '../../../core/services/spare-part.service';
import { ReportFormat, ReportService } from '../../../core/services/report.service';
import { DateRangeFilterComponent, DateRangeValue } from '../../../shared/components/date-range-filter.component';
import { apiErrorMessage } from '../../../shared/utils/api-error';
import { fromIsoDate, startOfToday, toIsoDate } from '../../../shared/utils/date-utils';

export interface KardexDialogData {
  part: SparePart;
  canManage: boolean;
}

/**
 * Kardex valorizado del repuesto: saldo inicial, cada entrada y salida con su
 * saldo y costo promedio ponderado, saldo final y registro de movimientos.
 */
@Component({
  selector: 'app-kardex-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatDialogModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatDatepickerModule,
    MatTooltipModule,
    MatSnackBarModule,
    MatProgressBarModule,
    DateRangeFilterComponent
  ],
  template: `
    <div class="flex items-start justify-between px-6 pt-5">
      <div>
        <h2 class="text-xl font-bold text-gray-900 flex items-center gap-2">
          <mat-icon class="text-primary-600">receipt_long</mat-icon> Kardex — {{ part.name }}
        </h2>
        <p class="text-sm text-gray-500">
          <span class="font-mono">{{ part.sku }}</span> · {{ part.brand || 'Sin marca' }} · {{ category(part.category) }}
          · Método: costo promedio ponderado
        </p>
      </div>
      <button mat-icon-button mat-dialog-close matTooltip="Cerrar"><mat-icon>close</mat-icon></button>
    </div>

    <mat-dialog-content class="!pt-2">
      <div class="flex flex-wrap items-start gap-3">
        <app-date-range-filter class="flex-1 min-w-[260px]" [from]="from" [to]="to" [max]="today" [compact]="true"
                               (rangeChange)="onRange($event)" />
        <div class="flex gap-2 pt-2">
          <button mat-stroked-button (click)="download('pdf')" [disabled]="downloading">
            <mat-icon>picture_as_pdf</mat-icon> PDF
          </button>
          <button mat-stroked-button (click)="download('xlsx')" [disabled]="downloading">
            <mat-icon>table_view</mat-icon> Excel
          </button>
          <button mat-raised-button color="primary" *ngIf="data.canManage" (click)="showForm = !showForm">
            <mat-icon>{{ showForm ? 'expand_less' : 'add' }}</mat-icon> Registrar movimiento
          </button>
        </div>
      </div>

      <!-- Registro de movimiento -->
      <form *ngIf="showForm" [formGroup]="form" (ngSubmit)="register()"
            class="border border-primary-100 bg-primary-50/40 rounded-lg p-4 mb-4 grid grid-cols-1 md:grid-cols-4 gap-3">
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Tipo de movimiento</mat-label>
          <mat-select formControlName="type">
            <mat-option *ngFor="let t of manualTypes" [value]="t.code">
              <mat-icon class="!mr-1" [class.text-green-600]="t.inbound" [class.text-red-600]="!t.inbound">
                {{ t.inbound ? 'south_west' : 'north_east' }}
              </mat-icon>{{ t.label }}
            </mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Cantidad</mat-label>
          <input matInput type="number" min="1" formControlName="quantity" />
          <mat-hint *ngIf="!isInbound">Disponible: {{ part.stock }}</mat-hint>
          <mat-error *ngIf="form.controls['quantity'].hasError('max')">Supera el stock disponible ({{ part.stock }})</mat-error>
          <mat-error *ngIf="form.controls['quantity'].hasError('min') || form.controls['quantity'].hasError('required')">Mayor que cero</mat-error>
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic" *ngIf="isPurchase">
          <mat-label>Costo unitario</mat-label>
          <span matTextPrefix>$&nbsp;</span>
          <input matInput type="number" min="0" step="0.01" formControlName="unitCost" />
          <mat-hint>Nuevo promedio: {{ previewAverage | currency }}</mat-hint>
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>Fecha</mat-label>
          <input matInput [matDatepicker]="movementPicker" formControlName="date" [max]="today" [min]="minDate"
                 placeholder="dd/mm/aaaa" />
          <mat-datepicker-toggle matIconSuffix [for]="movementPicker"></mat-datepicker-toggle>
          <mat-datepicker #movementPicker></mat-datepicker>
          <mat-hint *ngIf="minDate">Desde {{ minDate | date:'dd/MM/yyyy' }} (último movimiento)</mat-hint>
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic">
          <mat-label>{{ isPurchase ? 'N.º de factura' : 'Referencia' }}</mat-label>
          <input matInput formControlName="reference" maxlength="80" />
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic" *ngIf="isPurchase || form.value.type === 'SUPPLIER_RETURN'">
          <mat-label>Proveedor</mat-label>
          <input matInput formControlName="supplier" maxlength="80" />
        </mat-form-field>
        <mat-form-field subscriptSizing="dynamic" class="md:col-span-2">
          <mat-label>Observación</mat-label>
          <input matInput formControlName="notes" maxlength="300"
                 [placeholder]="isInbound ? 'p. ej. conteo físico' : 'p. ej. pieza dañada'" />
        </mat-form-field>
        <div class="md:col-span-4 flex justify-end gap-2">
          <button mat-button type="button" (click)="resetForm()">Limpiar</button>
          <button mat-raised-button color="primary" type="submit" [disabled]="form.invalid || saving">
            <mat-icon>save</mat-icon> Guardar movimiento
          </button>
        </div>
      </form>

      <mat-progress-bar *ngIf="loading" mode="indeterminate"></mat-progress-bar>

      <!-- Resumen -->
      <div *ngIf="kardex" class="grid grid-cols-2 md:grid-cols-5 gap-3 mb-4">
        <div class="rounded-lg bg-gray-50 p-3">
          <p class="text-xs text-gray-500 uppercase">Saldo inicial</p>
          <p class="text-lg font-semibold">{{ kardex.openingQuantity }} u.</p>
          <p class="text-xs text-gray-500">{{ kardex.openingValue | currency }}</p>
        </div>
        <div class="rounded-lg bg-green-50 p-3">
          <p class="text-xs text-green-700 uppercase">Entradas</p>
          <p class="text-lg font-semibold text-green-700">+{{ kardex.totalIn }} u.</p>
          <p class="text-xs text-green-700">{{ kardex.totalInValue | currency }}</p>
        </div>
        <div class="rounded-lg bg-red-50 p-3">
          <p class="text-xs text-red-700 uppercase">Salidas</p>
          <p class="text-lg font-semibold text-red-700">-{{ kardex.totalOut }} u.</p>
          <p class="text-xs text-red-700">{{ kardex.totalOutValue | currency }}</p>
        </div>
        <div class="rounded-lg bg-primary-50 p-3">
          <p class="text-xs text-primary-700 uppercase">Saldo final</p>
          <p class="text-lg font-semibold text-primary-700">{{ kardex.closingQuantity }} u.</p>
          <p class="text-xs text-primary-700">{{ kardex.closingValue | currency }}</p>
        </div>
        <div class="rounded-lg bg-amber-50 p-3">
          <p class="text-xs text-amber-700 uppercase">Costo promedio</p>
          <p class="text-lg font-semibold text-amber-700">{{ kardex.closingAverageCost | currency }}</p>
          <p class="text-xs" [class.text-red-600]="part.stock <= part.minStock" [class.text-amber-700]="part.stock > part.minStock">
            Mínimo: {{ part.minStock }} u.{{ part.stock <= part.minStock ? ' · reponer' : '' }}
          </p>
        </div>
      </div>

      <!-- Movimientos -->
      <div class="overflow-x-auto border rounded-lg" *ngIf="kardex">
        <table mat-table [dataSource]="kardex.movements" class="w-full text-sm">
          <ng-container matColumnDef="date">
            <th mat-header-cell *matHeaderCellDef>Fecha</th>
            <td mat-cell *matCellDef="let m">{{ m.date | date:'dd/MM/yyyy' }}</td>
          </ng-container>
          <ng-container matColumnDef="type">
            <th mat-header-cell *matHeaderCellDef>Movimiento</th>
            <td mat-cell *matCellDef="let m">
              <span class="inline-flex items-center gap-1 text-xs px-2 py-0.5 rounded-full"
                    [ngClass]="inbound(m) ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'">
                <mat-icon class="!text-sm !w-4 !h-4">{{ inbound(m) ? 'south_west' : 'north_east' }}</mat-icon>
                {{ typeLabel(m.type) }}
              </span>
            </td>
          </ng-container>
          <ng-container matColumnDef="detail">
            <th mat-header-cell *matHeaderCellDef>Referencia / detalle</th>
            <td mat-cell *matCellDef="let m" class="max-w-[220px]">
              <div class="truncate" [matTooltip]="detail(m)">{{ detail(m) || '—' }}</div>
              <div class="text-xs text-gray-400" *ngIf="m.user">{{ m.user }}</div>
            </td>
          </ng-container>
          <ng-container matColumnDef="in">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Entrada</th>
            <td mat-cell *matCellDef="let m" class="text-right text-green-700">{{ inbound(m) ? m.quantity : '' }}</td>
          </ng-container>
          <ng-container matColumnDef="out">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Salida</th>
            <td mat-cell *matCellDef="let m" class="text-right text-red-700">{{ inbound(m) ? '' : m.quantity }}</td>
          </ng-container>
          <ng-container matColumnDef="unitCost">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Costo unit.</th>
            <td mat-cell *matCellDef="let m" class="text-right">{{ m.unitCost | currency }}</td>
          </ng-container>
          <ng-container matColumnDef="totalCost">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Costo total</th>
            <td mat-cell *matCellDef="let m" class="text-right">{{ m.totalCost | currency }}</td>
          </ng-container>
          <ng-container matColumnDef="balance">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Saldo</th>
            <td mat-cell *matCellDef="let m" class="text-right font-semibold">{{ m.balanceQuantity }}</td>
          </ng-container>
          <ng-container matColumnDef="average">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Costo prom.</th>
            <td mat-cell *matCellDef="let m" class="text-right">{{ m.averageCost | currency }}</td>
          </ng-container>
          <ng-container matColumnDef="value">
            <th mat-header-cell *matHeaderCellDef class="!text-right">Valor saldo</th>
            <td mat-cell *matCellDef="let m" class="text-right">{{ m.balanceValue | currency }}</td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns; sticky: true"></tr>
          <tr mat-row *matRowDef="let row; columns: columns;"></tr>
        </table>
        <p *ngIf="!kardex.movements.length" class="text-center text-gray-500 py-6">
          Sin movimientos en el periodo seleccionado.
        </p>
      </div>
    </mat-dialog-content>
  `
})
export class KardexDialogComponent implements OnInit {
  part: SparePart;
  kardex: KardexResponse | null = null;
  loading = false;
  saving = false;
  downloading = false;
  showForm = false;
  from = '';
  to = '';
  today = startOfToday();
  minDate: Date | null = null;
  manualTypes = MOVEMENT_TYPES.filter(t => t.manual);
  columns = ['date', 'type', 'detail', 'in', 'out', 'unitCost', 'totalCost', 'balance', 'average', 'value'];
  form: FormGroup;

  constructor(
    @Inject(MAT_DIALOG_DATA) public data: KardexDialogData,
    private fb: FormBuilder,
    private sparePartService: SparePartService,
    private reportService: ReportService,
    private snackBar: MatSnackBar
  ) {
    this.part = { ...data.part };
    this.form = this.fb.group({
      type: ['PURCHASE' as MovementType, Validators.required],
      quantity: [1, [Validators.required, Validators.min(1)]],
      unitCost: [data.part.unitCost, [Validators.min(0)]],
      date: [startOfToday(), Validators.required],
      reference: [''],
      supplier: [''],
      notes: ['']
    });
    this.form.controls['type'].valueChanges.subscribe(() => this.updateValidators());
    this.updateValidators();
  }

  ngOnInit(): void {
    this.load();
  }

  get isInbound(): boolean {
    return movementTypeOption(this.form.value.type)?.inbound ?? true;
  }

  get isPurchase(): boolean {
    return this.form.value.type === 'PURCHASE';
  }

  get previewAverage(): number {
    const qty = Number(this.form.value.quantity) || 0;
    const cost = Number(this.form.value.unitCost) || 0;
    const stock = this.part.stock;
    return stock + qty > 0 ? (stock * this.part.unitCost + qty * cost) / (stock + qty) : cost;
  }

  category(code: string): string {
    return categoryLabel(code);
  }

  inbound(m: StockMovement): boolean {
    return movementTypeOption(m.type)?.inbound ?? true;
  }

  typeLabel(type: string): string {
    return movementTypeOption(type)?.label ?? type;
  }

  detail(m: StockMovement): string {
    return [m.reference, m.supplier, m.notes].filter(v => !!v).join(' · ');
  }

  onRange(range: DateRangeValue): void {
    this.from = range.from;
    this.to = range.to;
    this.load();
  }

  load(): void {
    this.loading = true;
    this.sparePartService.getKardex(this.part.id, this.from, this.to).subscribe({
      next: kardex => {
        this.kardex = kardex;
        this.part = { ...kardex.part };
        this.updateMinDate();
        this.updateValidators();
        this.loading = false;
      },
      error: err => {
        this.loading = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo cargar el kardex'), 'Cerrar', { duration: 4000 });
      }
    });
  }

  register(): void {
    if (this.form.invalid) return;
    const v = this.form.value;
    this.saving = true;
    this.sparePartService.registerMovement(this.part.id, {
      type: v.type,
      quantity: Number(v.quantity),
      unitCost: this.isPurchase ? Number(v.unitCost) : null,
      date: toIsoDate(v.date),
      reference: v.reference?.trim() || undefined,
      supplier: v.supplier?.trim() || undefined,
      notes: v.notes?.trim() || undefined
    }).subscribe({
      next: () => {
        this.saving = false;
        this.snackBar.open('Movimiento registrado en el kardex', 'Cerrar', { duration: 2500 });
        this.resetForm();
        this.load();
      },
      error: err => {
        this.saving = false;
        this.snackBar.open(apiErrorMessage(err, 'No se pudo registrar el movimiento'), 'Cerrar', { duration: 5000 });
      }
    });
  }

  resetForm(): void {
    this.form.reset({
      type: 'PURCHASE', quantity: 1, unitCost: this.part.unitCost, date: startOfToday(),
      reference: '', supplier: '', notes: ''
    });
  }

  download(format: ReportFormat): void {
    this.downloading = true;
    this.reportService.download('kardex', format, { sparePartId: this.part.id, from: this.from, to: this.to })
      .subscribe({
        next: () => this.downloading = false,
        error: err => {
          this.downloading = false;
          this.snackBar.open(apiErrorMessage(err, 'No se pudo generar el reporte'), 'Cerrar', { duration: 4000 });
        }
      });
  }

  /** Las salidas no pueden superar el stock y la compra exige costo unitario. */
  private updateValidators(): void {
    const quantity = this.form.controls['quantity'];
    quantity.setValidators(this.isInbound
      ? [Validators.required, Validators.min(1)]
      : [Validators.required, Validators.min(1), Validators.max(this.part.stock)]);
    quantity.updateValueAndValidity({ emitEvent: false });
    const cost = this.form.controls['unitCost'];
    cost.setValidators(this.isPurchase ? [Validators.required, Validators.min(0)] : [Validators.min(0)]);
    cost.updateValueAndValidity({ emitEvent: false });
  }

  /** El kardex no admite movimientos anteriores al último registrado. */
  private updateMinDate(): void {
    if (this.from || this.to) {
      // El filtro puede ocultar el último movimiento: se consulta el historial completo.
      this.sparePartService.getMovements({ sparePartId: this.part.id }).subscribe(list => {
        const last = list.map(m => m.date).sort().pop();
        this.minDate = fromIsoDate(last);
      });
      return;
    }
    const last = this.kardex?.movements[this.kardex.movements.length - 1];
    this.minDate = fromIsoDate(last?.date);
  }
}
