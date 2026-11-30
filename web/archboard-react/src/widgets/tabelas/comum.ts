import type { ResolvedTheme } from '../../contrato/widget';
import { formatNumber, toNumber, type FormatOptions } from '../comum/formato';

/** Texto da célula: número formatado ou o valor como texto. */
export function cellText(v: unknown, f: FormatOptions, locale: string): string {
  if (v === null || v === undefined) return '';
  return toNumber(v) !== null && typeof v !== 'boolean' && (typeof v === 'number' || f.format !== undefined) ? formatNumber(v, f, locale) : String(v);
}

/** Props da Table do Mantine com os tokens de tabela do painel. */
export function tableStyles(theme: ResolvedTheme) {
  return {
    fz: theme.table.fontSize + 1,
    verticalSpacing: 4,
    horizontalSpacing: 'xs',
    borderColor: theme.table.border,
    stripedColor: theme.table.stripe,
    highlightOnHover: true,
    highlightOnHoverColor: theme.table.hover,
    style: { color: theme.table.text, fontFamily: theme.table.fontFamily },
  } as const;
}
