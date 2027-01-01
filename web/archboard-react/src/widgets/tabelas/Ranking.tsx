// ranking (RFC-003, seção 4.1): soma por categoria, do maior para o menor, com barra proporcional. Com
// `asReceived`, as linhas aparecem como vieram: quem calculou a ordem e as posições foi o servidor.
import { useMemo } from 'react';
import { Stack, Table } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, SELECT_EVENT, catalogWidget, role } from '../comum/definir';
import { formatNumber, toNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo } from '../comum/Titulo';
import { selectable, tableStyles } from './comum';

export interface RankingProps {
  title?: I18nText;
  limit?: number;
  format?: NumberFormat;
  decimals?: number;
  bars?: boolean;
  /** Uma linha por linha recebida, na ordem recebida, sem somar nem ordenar. Padrão falso. */
  asReceived?: boolean;
}

export interface RankingItem { name: string; value: number }

/** Linha desenhada: `position` nula não mostra número, e `value` nulo aparece como "—". */
export interface RankingRow { name: string; value: number | null; position: number | null }

/** As linhas como vieram; a posição é a do campo `pos` ou, sem ele, a ordem da linha. */
export function receivedRows(rows: readonly Readonly<Record<string, unknown>>[], cat: string | undefined, val: string | undefined, pos: string | undefined, limit: number): RankingRow[] {
  if (!cat || !val) return [];
  return rows.slice(0, Math.max(1, limit)).map((r, i) => ({
    name: String(r[cat] ?? ''),
    value: toNumber(r[val]),
    position: pos ? toNumber(r[pos]) : i + 1,
  }));
}

export function rankingItems(rows: readonly Readonly<Record<string, unknown>>[], cat: string | undefined, val: string | undefined, limit: number): RankingItem[] {
  if (!cat || !val) return [];
  const sums = new Map<string, number>();
  for (const r of rows) {
    const n = toNumber(r[val]);
    if (n === null) continue;
    const k = String(r[cat] ?? '');
    sums.set(k, (sums.get(k) ?? 0) + n);
  }
  return [...sums].map(([name, value]) => ({ name, value })).sort((a, b) => b.value - a.value).slice(0, Math.max(1, limit));
}

function Ranking({ props, data, size, theme, emit }: WidgetRenderProps<RankingProps>) {
  const { locale } = useArchBoard();
  const cat = fieldOf(data, 'category');
  const val = fieldOf(data, 'value');
  const pos = fieldOf(data, 'position');
  const items = useMemo<RankingRow[]>(() => {
    const limit = Math.floor(props.limit ?? 10);
    return props.asReceived === true
      ? receivedRows(data.rows ?? [], cat, val, pos, limit)
      : rankingItems(data.rows ?? [], cat, val, limit).map((it, i) => ({ ...it, position: i + 1 }));
  }, [data.rows, cat, val, pos, props.limit, props.asReceived]);
  const max = Math.max(0, ...items.map((i) => i.value ?? 0));
  const fmt = { format: props.format, decimals: props.decimals, unit: unitOf(data, val) };
  const bars = props.bars !== false;
  return (
    <Stack gap={4} h="100%" p={8} style={{ fontFamily: theme.table.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <div style={{ flex: 1, minHeight: 0, overflow: 'auto', maxHeight: size.height - (props.title ? 24 : 0) - 16 }}>
        <Table {...tableStyles(theme)} withRowBorders={false}>
          <Table.Tbody>
            {items.map((it, i) => (
              // Com `asReceived` o nome pode repetir: a chave é a linha.
              <Table.Tr key={props.asReceived === true ? i : it.name}{...selectable(() => emit('select', { field: cat, value: it.name }))}>
                <Table.Td style={{ width: '2.5em', color: theme.table.dimmed, fontVariantNumeric: 'tabular-nums' }}>{it.position === null ? '' : formatNumber(it.position, { format: 'integer' }, locale)}</Table.Td>
                <Table.Td style={{ whiteSpace: 'nowrap' }}>{it.name}</Table.Td>
                {bars && (
                  <Table.Td style={{ width: '40%' }} aria-hidden>
                    <div style={{ height: 8, borderRadius: 4, background: theme.tokens.grid }}>
                      <div style={{ height: 8, borderRadius: 4, width: `${max > 0 ? Math.max(0, ((it.value ?? 0) / max) * 100) : 0}%`, background: theme.palette[0] }} />
                    </div>
                  </Table.Td>
                )}
                <Table.Td style={{ textAlign: 'right', fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>{formatNumber(it.value, fmt, locale)}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </div>
    </Stack>
  );
}

export const ranking = catalogWidget<RankingProps>({
  type: 'ranking',
  category: 'table',
  icon: 'ranking',
  defaultSize: { grid: { w: 8, h: 12 }, canvas: { w: 400, h: 300 } },
  minSize: { grid: { w: 4, h: 6 }, canvas: { w: 200, h: 140 } },
  defaultProps: { limit: 10, format: 'number', bars: true },
  roles: [role('category', 'dimension', true), role('value', 'measure', true), role('position', 'measure', false)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals,
    { path: 'limit', label: 'widget.config.limite', kind: 'number' },
    { path: 'bars', label: 'widget.config.barras', kind: 'boolean' },
    { path: 'asReceived', label: 'widget.config.como-recebido', kind: 'boolean' }],
  events: [SELECT_EVENT],
  render: Ranking,
});
