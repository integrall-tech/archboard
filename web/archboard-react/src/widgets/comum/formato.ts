// Formato de números (RFC-003, seção 4.1; spec widgets, "Formato de números"), no idioma do provider.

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
