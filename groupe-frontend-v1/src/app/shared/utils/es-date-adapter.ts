import { Injectable } from '@angular/core';
import { MatDateFormats, NativeDateAdapter } from '@angular/material/core';
import { MatDatepickerIntl } from '@angular/material/datepicker';

/**
 * Adaptador de fechas en español (Venezuela): muestra y acepta fechas escritas
 * como dd/mm/aaaa (también dd-mm-aaaa o dd.mm.aaaa) y la semana empieza el lunes.
 */
@Injectable()
export class EsDateAdapter extends NativeDateAdapter {
  override getFirstDayOfWeek(): number {
    return 1;
  }

  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  override parse(value: any, parseFormat?: any): Date | null {
    if (typeof value === 'string') {
      const text = value.trim();
      if (!text) return null;
      const match = /^(\d{1,2})[\/.\-](\d{1,2})[\/.\-](\d{2}|\d{4})$/.exec(text);
      if (match) {
        const day = Number(match[1]);
        const month = Number(match[2]) - 1;
        let year = Number(match[3]);
        if (year < 100) year += 2000;
        const date = new Date(year, month, day);
        // Rechaza fechas imposibles como 31/02/2026
        if (date.getFullYear() === year && date.getMonth() === month && date.getDate() === day) {
          return date;
        }
        return this.invalid();
      }
      const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text);
      if (iso) {
        return new Date(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3]));
      }
      return this.invalid();
    }
    return super.parse(value, parseFormat);
  }

  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  override format(date: Date, displayFormat: any): string {
    if (displayFormat === ES_DATE_FORMATS.display.dateInput) {
      const d = String(date.getDate()).padStart(2, '0');
      const m = String(date.getMonth() + 1).padStart(2, '0');
      return `${d}/${m}/${date.getFullYear()}`;
    }
    return super.format(date, displayFormat);
  }
}

export const ES_DATE_FORMATS: MatDateFormats = {
  parse: { dateInput: null },
  display: {
    dateInput: { year: 'numeric', month: '2-digit', day: '2-digit' },
    monthLabel: { month: 'short' },
    monthYearLabel: { year: 'numeric', month: 'long' },
    dateA11yLabel: { year: 'numeric', month: 'long', day: 'numeric' },
    monthYearA11yLabel: { year: 'numeric', month: 'long' }
  }
};

/** Textos del calendario en español */
@Injectable()
export class EsDatepickerIntl extends MatDatepickerIntl {
  override calendarLabel = 'Calendario';
  override openCalendarLabel = 'Abrir calendario';
  override closeCalendarLabel = 'Cerrar calendario';
  override prevMonthLabel = 'Mes anterior';
  override nextMonthLabel = 'Mes siguiente';
  override prevYearLabel = 'Año anterior';
  override nextYearLabel = 'Año siguiente';
  override prevMultiYearLabel = '24 años anteriores';
  override nextMultiYearLabel = '24 años siguientes';
  override switchToMonthViewLabel = 'Elegir fecha';
  override switchToMultiYearViewLabel = 'Elegir mes y año';
  override startDateLabel = 'Fecha inicial';
  override endDateLabel = 'Fecha final';
  override comparisonDateLabel = 'Rango de comparación';
}
