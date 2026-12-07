/**
 * Conversión entre fechas ISO (YYYY-MM-DD, formato de la API) y objetos Date
 * locales, sin desplazamientos por zona horaria.
 */
export function fromIsoDate(value: string | null | undefined): Date | null {
  if (!value) return null;
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
  if (!match) return null;
  return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
}

export function toIsoDate(value: Date | string | null | undefined): string {
  if (!value) return '';
  if (typeof value === 'string') return value.slice(0, 10);
  if (isNaN(value.getTime())) return '';
  const y = value.getFullYear();
  const m = String(value.getMonth() + 1).padStart(2, '0');
  const d = String(value.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function startOfToday(): Date {
  const now = new Date();
  return new Date(now.getFullYear(), now.getMonth(), now.getDate());
}

export function addDays(date: Date, days: number): Date {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

/** Rango rápido para los selectores de periodo */
export interface DatePreset {
  label: string;
  range: () => { from: Date; to: Date };
}

export const DATE_PRESETS: DatePreset[] = [
  { label: 'Hoy', range: () => ({ from: startOfToday(), to: startOfToday() }) },
  { label: 'Últimos 7 días', range: () => ({ from: addDays(startOfToday(), -6), to: startOfToday() }) },
  { label: 'Últimos 30 días', range: () => ({ from: addDays(startOfToday(), -29), to: startOfToday() }) },
  {
    label: 'Este mes',
    range: () => { const t = startOfToday(); return { from: new Date(t.getFullYear(), t.getMonth(), 1), to: t }; }
  },
  {
    label: 'Mes anterior',
    range: () => {
      const t = startOfToday();
      return { from: new Date(t.getFullYear(), t.getMonth() - 1, 1), to: new Date(t.getFullYear(), t.getMonth(), 0) };
    }
  },
  {
    label: 'Últimos 3 meses',
    range: () => { const t = startOfToday(); return { from: new Date(t.getFullYear(), t.getMonth() - 3, t.getDate() + 1), to: t }; }
  },
  {
    label: 'Últimos 6 meses',
    range: () => { const t = startOfToday(); return { from: new Date(t.getFullYear(), t.getMonth() - 6, t.getDate() + 1), to: t }; }
  },
  {
    label: 'Este año',
    range: () => { const t = startOfToday(); return { from: new Date(t.getFullYear(), 0, 1), to: t }; }
  },
  {
    label: 'Año anterior',
    range: () => { const y = startOfToday().getFullYear() - 1; return { from: new Date(y, 0, 1), to: new Date(y, 11, 31) }; }
  }
];
