// Formato de números e de datas (RFC-003, seção 4.1; spec widgets, "Formato de números" e "Datas nas
// tabelas"), no idioma do provider.

export type NumberFormat = 'number' | 'integer' | 'currency' | 'percent' | 'compact';

export interface FormatOptions {
  format?: NumberFormat;
  decimals?: number;
  /** Código ISO 4217. Sem ele, vem do `unit` do campo. */
  currency?: string;
  /** `unit` do campo. */
  unit?: string;
}

const CURRENCY = /^[A-Z]{3}$/;

/** Valor numérico de uma célula, ou null. Aceita número e texto numérico. */
export function toNumber(v: unknown): number | null {
  if (typeof v === 'number') return Number.isFinite(v) ? v : null;
  if (typeof v === 'string' && v.trim() !== '') {
    const n = Number(v);
    return Number.isFinite(n) ? n : null;
  }
  return null;
}

function digits(decimals: number | undefined, fallbackMax: number, fallbackMin = 0) {
  const d = typeof decimals === 'number' && Number.isInteger(decimals) && decimals >= 0 && decimals <= 10 ? decimals : undefined;
  return d === undefined
    ? { minimumFractionDigits: fallbackMin, maximumFractionDigits: fallbackMax }
    : { minimumFractionDigits: d, maximumFractionDigits: d };
}

/** Opções do Intl para o formato. `percent` recebe pontos percentuais (71 é 71%). */
export function numberFormatOptions(o: FormatOptions): Intl.NumberFormatOptions {
  const currency = o.currency && CURRENCY.test(o.currency) ? o.currency : o.unit && CURRENCY.test(o.unit) ? o.unit : undefined;
  switch (o.format) {
    case 'integer':
      return digits(o.decimals, 0);
    case 'currency':
      return currency ? { style: 'currency', currency, ...digits(o.decimals, 2, 2) } : digits(o.decimals, 2);
    case 'percent':
      return { style: 'percent', ...digits(o.decimals, 1) };
    case 'compact':
      return { notation: 'compact', ...(currency ? { style: 'currency', currency } : {}), ...digits(o.decimals, 1) };
    default:
      return digits(o.decimals, 2);
  }
}

const cache = new Map<string, Intl.NumberFormat>();

export function formatNumber(value: unknown, o: FormatOptions, locale: string): string {
  const n = toNumber(value);
  if (n === null) return '—';
  const opts = numberFormatOptions(o);
  const key = `${locale}|${JSON.stringify(opts)}`;
  let nf = cache.get(key);
  if (!nf) {
    nf = new Intl.NumberFormat(locale, opts);
    cache.set(key, nf);
  }
  return nf.format(o.format === 'percent' ? n / 100 : n);
}

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;
const DATE_TIME = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/;
const dateCache = new Map<string, Intl.DateTimeFormat>();

/**
 * Data de um campo `date` ou `datetime` do contrato de saída; null quando o tipo é outro ou o valor não é uma
 * data. A data sem hora é montada no fuso local: `new Date('2026-12-13')` seria a meia-noite em UTC, e o dia
 * mudaria a oeste de Greenwich.
 */
export function formatDate(value: unknown, type: string | null | undefined, locale: string): string | null {
  if ((type !== 'date' && type !== 'datetime') || typeof value !== 'string') return null;
  const day = DATE_ONLY.exec(value);
  if (!day && !DATE_TIME.test(value)) return null;
  const d = day ? new Date(Number(day[1]), Number(day[2]) - 1, Number(day[3])) : new Date(value);
  if (Number.isNaN(d.getTime()) || (day && d.getDate() !== Number(day[3]))) return null;
  const time = type === 'datetime' && !day;
  const key = `${locale}|${time}`;
  let f = dateCache.get(key);
  if (!f) {
    f = new Intl.DateTimeFormat(locale, time ? { dateStyle: 'short', timeStyle: 'short' } : { dateStyle: 'short' });
    dateCache.set(key, f);
  }
  return f.format(d);
}
