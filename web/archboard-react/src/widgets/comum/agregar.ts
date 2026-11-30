// Indicadores com várias linhas (RFC-003, seção 4.1): soma de cada medida ou primeira linha.
import { toNumber } from './formato';

export type Aggregate = 'sum' | 'first';

export function aggregate(rows: readonly Readonly<Record<string, unknown>>[] | undefined, field: string | undefined, mode: Aggregate = 'sum'): number | null {
  if (!field || !rows || rows.length === 0) return null;
  if (mode === 'first') return toNumber(rows[0]![field]);
  let total = 0;
  let any = false;
  for (const r of rows) {
    const n = toNumber(r[field]);
    if (n !== null) { total += n; any = true; }
  }
  return any ? total : null;
}
