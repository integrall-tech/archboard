// Valores de período e de data (tarefa 3.6; spec viewer, "Valores de período"; RFC-004, seção 1.1).
// Presets calculados no fuso do navegador; o servidor recebe sempre { inicio, fim } em datas ISO.

export interface DateRange {
  inicio: string;
  fim: string;
}

export const DATE_RANGE_PRESETS = ['today', 'yesterday', 'last7Days', 'last30Days', 'thisMonth', 'lastMonth', 'thisYear'] as const;
export type DateRangePreset = (typeof DATE_RANGE_PRESETS)[number];

const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/;
const MONTH = /^(\d{4})-(\d{2})$/;

const pad = (n: number) => String(n).padStart(2, '0');
/** Data local (não UTC) em AAAA-MM-DD. */
export const isoDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

function validDate(s: string): boolean {
  const m = ISO_DATE.exec(s);
  if (!m) return false;
  const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return d.getFullYear() === Number(m[1]) && d.getMonth() === Number(m[2]) - 1 && d.getDate() === Number(m[3]);
}

const addDays = (d: Date, n: number) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);

export function monthRange(year: number, month1: number): DateRange {
  return { inicio: isoDate(new Date(year, month1 - 1, 1)), fim: isoDate(new Date(year, month1, 0)) };
}

export function presetRange(preset: DateRangePreset, now: Date): DateRange {
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  switch (preset) {
    case 'today': return { inicio: isoDate(today), fim: isoDate(today) };
    case 'yesterday': { const y = addDays(today, -1); return { inicio: isoDate(y), fim: isoDate(y) }; }
    case 'last7Days': return { inicio: isoDate(addDays(today, -6)), fim: isoDate(today) };
    case 'last30Days': return { inicio: isoDate(addDays(today, -29)), fim: isoDate(today) };
    case 'thisMonth': return monthRange(today.getFullYear(), today.getMonth() + 1);
    case 'lastMonth': return monthRange(today.getMonth() === 0 ? today.getFullYear() - 1 : today.getFullYear(), today.getMonth() === 0 ? 12 : today.getMonth());
    case 'thisYear': return { inicio: `${today.getFullYear()}-01-01`, fim: `${today.getFullYear()}-12-31` };
  }
}

/** Objeto, mês "AAAA-MM" ou preset; o resto é ausente. */
export function toDateRange(value: unknown, now: Date): DateRange | undefined {
  if (typeof value === 'string') {
    if ((DATE_RANGE_PRESETS as readonly string[]).includes(value)) return presetRange(value as DateRangePreset, now);
    const m = MONTH.exec(value);
    if (m && Number(m[2]) >= 1 && Number(m[2]) <= 12) return monthRange(Number(m[1]), Number(m[2]));
    return undefined;
  }
  if (value && typeof value === 'object') {
    const { inicio, fim } = value as Record<string, unknown>;
    if (typeof inicio === 'string' && typeof fim === 'string' && validDate(inicio) && validDate(fim) && inicio <= fim) return { inicio, fim };
  }
  return undefined;
}

/** "AAAA-MM-DD", today ou yesterday. */
export function toDate(value: unknown, now: Date): string | undefined {
  if (value === 'today') return isoDate(now);
  if (value === 'yesterday') return isoDate(addDays(now, -1));
  return typeof value === 'string' && validDate(value) ? value : undefined;
}
