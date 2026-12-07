import { Component, EventEmitter, Input, OnChanges, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';

import { DATE_PRESETS, DatePreset, fromIsoDate, toIsoDate } from '../utils/date-utils';

export interface DateRangeValue {
  /** YYYY-MM-DD o cadena vacía */
  from: string;
  to: string;
}

/**
 * Selector de periodo con calendario de rango (un clic para el inicio y otro
 * para el fin), escritura manual dd/mm/aaaa, atajos rápidos y botón limpiar.
 */
@Component({
  selector: 'app-date-range-filter',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatDatepickerModule,
    MatButtonModule,
    MatIconModule,
    MatMenuModule,
    MatTooltipModule
  ],
  template: `
    <div class="flex items-start gap-1">
      <mat-form-field class="flex-1" [subscriptSizing]="compact ? 'dynamic' : 'fixed'">
        <mat-label>{{ label }}</mat-label>
        <mat-date-range-input [formGroup]="range" [rangePicker]="picker" [max]="max">
          <input matStartDate formControlName="start" placeholder="dd/mm/aaaa" (dateChange)="emit()" />
          <input matEndDate formControlName="end" placeholder="dd/mm/aaaa" (dateChange)="emit()" />
        </mat-date-range-input>
        <button *ngIf="range.value.start || range.value.end" matSuffix mat-icon-button type="button"
                matTooltip="Limpiar fechas" (click)="clear()">
          <mat-icon>close</mat-icon>
        </button>
        <mat-datepicker-toggle matIconSuffix [for]="picker"></mat-datepicker-toggle>
        <mat-date-range-picker #picker>
          <mat-date-range-picker-actions>
            <button mat-button matDateRangePickerCancel>Cancelar</button>
            <button mat-raised-button color="primary" matDateRangePickerApply (click)="emitSoon()">Aplicar</button>
          </mat-date-range-picker-actions>
        </mat-date-range-picker>
        <mat-hint *ngIf="!compact">Escriba dd/mm/aaaa o elija en el calendario</mat-hint>
        <mat-error *ngIf="range.controls.start.hasError('matStartDateInvalid') || range.controls.end.hasError('matEndDateInvalid')">
          La fecha final debe ser posterior a la inicial
        </mat-error>
        <mat-error *ngIf="range.controls.start.hasError('matDatepickerParse') || range.controls.end.hasError('matDatepickerParse')">
          Fecha no válida (use dd/mm/aaaa)
        </mat-error>
      </mat-form-field>
      <button mat-icon-button type="button" class="mt-2" [matMenuTriggerFor]="presetMenu" matTooltip="Periodos rápidos">
        <mat-icon>date_range</mat-icon>
      </button>
      <mat-menu #presetMenu="matMenu">
        <button mat-menu-item *ngFor="let p of presets" (click)="applyPreset(p)">{{ p.label }}</button>
      </mat-menu>
    </div>
  `
})
export class DateRangeFilterComponent implements OnChanges {
  @Input() label = 'Periodo';
  @Input() from = '';
  @Input() to = '';
  /** Fecha máxima seleccionable (por defecto sin límite) */
  @Input() max: Date | null = null;
  /** Oculta la ayuda inferior para usar en barras de filtros */
  @Input() compact = false;
  @Output() rangeChange = new EventEmitter<DateRangeValue>();

  presets = DATE_PRESETS;
  private lastEmitted = '';

  range = new FormGroup({
    start: new FormControl<Date | null>(null),
    end: new FormControl<Date | null>(null)
  });

  ngOnChanges(): void {
    this.range.setValue({ start: fromIsoDate(this.from), end: fromIsoDate(this.to) }, { emitEvent: false });
    this.lastEmitted = `${this.from || ''}|${this.to || ''}`;
  }

  applyPreset(preset: DatePreset): void {
    const { from, to } = preset.range();
    this.range.setValue({ start: from, end: to });
    this.emit();
  }

  clear(): void {
    this.range.setValue({ start: null, end: null });
    this.emit();
  }

  /** El botón Aplicar asigna los valores después del clic */
  emitSoon(): void {
    setTimeout(() => this.emit());
  }

  emit(): void {
    if (this.range.invalid) return;
    const value: DateRangeValue = {
      from: toIsoDate(this.range.value.start ?? null),
      to: toIsoDate(this.range.value.end ?? null)
    };
    const key = `${value.from}|${value.to}`;
    if (key === this.lastEmitted) return;
    this.lastEmitted = key;
    this.rangeChange.emit(value);
  }
}
