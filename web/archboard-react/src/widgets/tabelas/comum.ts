import type { ResolvedTheme } from '../../contrato/widget';
import { formatDate, formatNumber, toNumber, type FormatOptions } from '../comum/formato';

/** Texto da célula: data pelo tipo do campo, número formatado ou o valor como texto. */
export function cellText(v: unknown, f: FormatOptions & { type?: string | null }, locale: string): string {
  if (v === null || v === undefined) return '';
  const date = formatDate(v, f.type, locale);
  if (date !== null) return date;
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

/** Linha ou célula que emite `select`: clique, Enter ou Espaço (navegação por teclado, RFC-001). */
export function selectable(onSelect: () => void) {
  return {
    tabIndex: 0,
    onClick: onSelect,
    onKeyDown: (e: { key: string; preventDefault: () => void }) => {
      if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onSelect(); }
    },
    style: { cursor: 'pointer' },
  };
}
