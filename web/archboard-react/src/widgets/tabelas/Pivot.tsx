// pivot (RFC-003, seção 4.1): linhas por uma ou mais dimensões, colunas por uma dimensão, soma dos
// valores em cada célula e totais.
import { useMemo } from 'react';
import { Stack, Table } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, SELECT_EVENT, catalogWidget, role } from '../comum/definir';
import { formatNumber, toNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, fieldsOf, unitOf } from '../comum/papeis';
import { Titulo } from '../comum/Titulo';
import { tableStyles } from './comum';

export interface PivotProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  totals?: boolean;
}

export interface PivotModel {
  columns: string[];
  rows: { labels: string[]; cells: (number | null)[]; total: number }[];
  columnTotals: number[];
  total: number;
}

export function pivot(data: readonly Readonly<Record<string, unknown>>[], rowFields: readonly string[], colField: string | undefined, val: string): PivotModel {
  const columns: string[] = [];
  const colIndex = new Map<string, number>();
  const byRow = new Map<string, { labels: string[]; cells: Map<number, number> }>();
  for (const r of data) {
    const n = toNumber(r[val]);
    if (n === null) continue;
    const c = colField ? String(r[colField] ?? '') : '';
    if (!colIndex.has(c)) { colIndex.set(c, columns.length); columns.push(c); }
    const labels = rowFields.map((f) => String(r[f] ?? ''));
    const key = JSON.stringify(labels);
    if (!byRow.has(key)) byRow.set(key, { labels, cells: new Map() });
    const cells = byRow.get(key)!.cells;
    const i = colIndex.get(c)!;
    cells.set(i, (cells.get(i) ?? 0) + n);
  }
  const rows = [...byRow.values()].map(({ labels, cells }) => {
    const arr = columns.map((_, i) => cells.get(i) ?? null);
    return { labels, cells: arr, total: arr.reduce<number>((s, x) => s + (x ?? 0), 0) };
  });
  const columnTotals = columns.map((_, i) => rows.reduce((s, r) => s + (r.cells[i] ?? 0), 0));
  return { columns, rows, columnTotals, total: columnTotals.reduce((s, x) => s + x, 0) };
}

function Pivot({ props, data, size, theme, emit }: WidgetRenderProps<PivotProps>) {
  const { locale, i18n } = useArchBoard();
  const rowFields = fieldsOf(data, 'rows');
  const colField = fieldOf(data, 'columns');
  const val = fieldOf(data, 'value')!;
  const model = useMemo(() => pivot(data.rows ?? [], rowFields, colField, val), [data.rows, rowFields, colField, val]);
  const fmt = (v: number | null) => (v === null ? '' : formatNumber(v, { format: props.format, decimals: props.decimals, unit: unitOf(data, val) }, locale));
  const totals = props.totals !== false;
  const showCols = colField !== undefined;
  const totalLabel = i18n.t('widget.tabela.total');
  const num = { textAlign: 'right', fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' } as const;
  const head = { background: theme.table.headerBackground, color: theme.table.dimmed, whiteSpace: 'nowrap' } as const;
  return (
    <Stack gap={4} h="100%" p={8} style={{ fontFamily: theme.table.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <div style={{ flex: 1, minHeight: 0, overflow: 'auto', maxHeight: size.height - (props.title ? 24 : 0) - 16 }}>
        <Table {...tableStyles(theme)} withColumnBorders stickyHeader>
          <Table.Thead>
            <Table.Tr>
              {rowFields.map((f) => <Table.Th key={f} style={head}>{f}</Table.Th>)}
              {showCols ? model.columns.map((c) => <Table.Th key={c} style={{ ...head, textAlign: 'right' }}>{c}</Table.Th>) : <Table.Th style={{ ...head, textAlign: 'right' }}>{val}</Table.Th>}
              {totals && showCols && <Table.Th style={{ ...head, textAlign: 'right' }}>{totalLabel}</Table.Th>}
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {model.rows.map((r) => (
              <Table.Tr key={JSON.stringify(r.labels)}>
                {r.labels.map((l, i) => (
                  <Table.Td key={i} onClick={() => emit('select', { field: rowFields[i], value: l })} style={{ cursor: 'pointer', whiteSpace: 'nowrap' }}>{l}</Table.Td>
                ))}
                {r.cells.map((v, i) => <Table.Td key={`c${i}`} style={num}>{fmt(v)}</Table.Td>)}
                {totals && showCols && <Table.Td style={{ ...num, fontWeight: 600 }}>{fmt(r.total)}</Table.Td>}
              </Table.Tr>
            ))}
          </Table.Tbody>
          {totals && (
            <Table.Tfoot>
              <Table.Tr style={{ fontWeight: 600 }}>
                <Table.Td colSpan={Math.max(1, rowFields.length)}>{totalLabel}</Table.Td>
                {model.columnTotals.map((v, i) => <Table.Td key={i} style={num}>{fmt(v)}</Table.Td>)}
                {showCols && <Table.Td style={num}>{fmt(model.total)}</Table.Td>}
              </Table.Tr>
            </Table.Tfoot>
          )}
        </Table>
      </div>
    </Stack>
  );
}

export const pivotTable = catalogWidget<PivotProps>({
  type: 'pivot',
  category: 'table',
  icon: 'pivot',
  defaultSize: { grid: { w: 12, h: 14 }, canvas: { w: 560, h: 320 } },
  minSize: { grid: { w: 6, h: 8 }, canvas: { w: 240, h: 160 } },
  defaultProps: { format: 'number', totals: true },
  roles: [role('rows', 'dimension', true, true), role('columns', 'dimension', false), role('value', 'measure', true)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals, { path: 'totals', label: 'widget.config.totais', kind: 'boolean' }],
  events: [SELECT_EVENT],
  render: Pivot,
});
