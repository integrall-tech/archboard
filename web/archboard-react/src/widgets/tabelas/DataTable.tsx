// data-table (RFC-003, seção 4.1; ADR-020): modelo da TanStack Table (ordenação, paginação) desenhado
// com a Table do Mantine e os tokens de tabela do painel.
import { useMemo, useState } from 'react';
import { Group, Pagination, Stack, Table, Text, UnstyledButton } from '@mantine/core';
import {
  createColumnHelper, createPaginatedRowModel, createSortedRowModel, rowPaginationFeature, rowSortingFeature, tableFeatures, useTable,
  type PaginationState, type SortingState,
} from '@tanstack/react-table';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, SELECT_EVENT, catalogWidget } from '../comum/definir';
import { formatNumber, toNumber, type NumberFormat } from '../comum/formato';
import { unitOf } from '../comum/papeis';
import { Titulo } from '../comum/Titulo';
import { cellText, selectable, tableStyles } from './comum';

export interface TableColumn {
  field: string;
  label?: I18nText;
  format?: NumberFormat;
  decimals?: number;
}

export interface DataTableProps {
  title?: I18nText;
  columns?: readonly TableColumn[];
  pageSize?: number;
  sortable?: boolean;
  striped?: boolean;
}

type Row = Readonly<Record<string, unknown>>;
// Módulo: features estáveis, como pede a TanStack Table 9.
const features = tableFeatures({
  rowSortingFeature,
  rowPaginationFeature,
  sortedRowModel: createSortedRowModel(),
  paginatedRowModel: createPaginatedRowModel(),
});
const helper = createColumnHelper<typeof features, Row>();

function DataTable({ props, data, size, theme, emit }: WidgetRenderProps<DataTableProps>) {
  const { locale, i18n } = useArchBoard();
  const rows = useMemo(() => data.rows ?? [], [data.rows]);
  const cols = useMemo<readonly TableColumn[]>(() => {
    if (props.columns && props.columns.length > 0) return props.columns;
    const names = data.fields?.length ? data.fields.map((f) => f.field) : Object.keys(rows[0] ?? {});
    return names.map((field) => ({ field }));
  }, [props.columns, data.fields, rows]);

  const columns = useMemo(() => helper.columns(cols.map((c) => helper.accessor((r: Row) => r[c.field], {
    id: c.field,
    header: c.label ? resolveText(c.label, i18n) : c.field,
    sortFn: (a, b, id) => {
      const x = a.getValue(id); const y = b.getValue(id);
      const nx = toNumber(x); const ny = toNumber(y);
      if (nx !== null && ny !== null) return nx - ny;
      return String(x ?? '').localeCompare(String(y ?? ''), locale);
    },
  }))), [cols, i18n, locale]);
  const formats = useMemo(() => new Map(cols.map((c) => [c.field, { format: c.format, decimals: c.decimals, unit: unitOf(data, c.field),
    type: data.fields?.find((f) => f.field === c.field)?.type }])), [cols, data]);

  const pageSize = Math.max(1, Math.floor(props.pageSize ?? 10));
  const [sorting, setSorting] = useState<SortingState>([]);
  const [pagination, setPagination] = useState<PaginationState>({ pageIndex: 0, pageSize });
  const table = useTable({
    features,
    data: rows as Row[],
    columns,
    state: { sorting, pagination: { ...pagination, pageSize } },
    onSortingChange: setSorting,
    onPaginationChange: setPagination,
    enableSorting: props.sortable !== false,
  });
  const pages = table.getPageCount();
  // Coluna numérica (pela primeira linha com valor): cabeçalho alinhado à direita, como as células.
  const numericColumns = useMemo(() => new Set(cols.filter((c) => {
    const v = rows.find((r) => r[c.field] !== null && r[c.field] !== undefined)?.[c.field];
    return typeof v === 'number';
  }).map((c) => c.field)), [cols, rows]);
  const page = pagination.pageIndex;
  const setPage = (n: number) => setPagination((p) => ({ ...p, pageIndex: n }));
  const styles = tableStyles(theme);

  return (
    <Stack gap={4} h="100%" p={8} style={{ fontFamily: theme.table.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <div style={{ flex: 1, minHeight: 0, overflow: 'auto', maxHeight: size.height - (props.title ? 24 : 0) - (pages > 1 ? 44 : 16) }}>
        <Table {...styles} striped={props.striped === true} stickyHeader>
          <Table.Thead>
            {table.getHeaderGroups().map((hg) => (
              <Table.Tr key={hg.id}>
                {hg.headers.map((h) => {
                  const dir = h.column.getIsSorted();
                  const label = String(h.column.columnDef.header ?? h.id);
                  return (
                    <Table.Th key={h.id} aria-sort={dir === 'asc' ? 'ascending' : dir === 'desc' ? 'descending' : undefined}
                      style={{ background: theme.table.headerBackground, color: theme.table.dimmed, whiteSpace: 'nowrap', textAlign: numericColumns.has(h.id) ? 'right' : undefined }}>
                      {h.column.getCanSort()
                        ? <UnstyledButton onClick={h.column.getToggleSortingHandler()} style={{ color: 'inherit', font: 'inherit', fontWeight: 600 }}
                            aria-label={i18n.t('widget.tabela.ordenar', { column: label })}>
                            {label}{dir === 'asc' ? ' ▲' : dir === 'desc' ? ' ▼' : ''}
                          </UnstyledButton>
                        : label}
                    </Table.Th>
                  );
                })}
              </Table.Tr>
            ))}
          </Table.Thead>
          <Table.Tbody>
            {table.getRowModel().rows.map((r) => (
              // Pelo teclado, a linha emite o select da primeira coluna; com o mouse, o da célula clicada.
              <Table.Tr key={r.id} {...selectable(() => { const c = r.getAllCells()[0]; if (c) emit('select', { field: c.column.id, value: c.getValue() }); })}>
                {r.getAllCells().map((c) => {
                  const numeric = toNumber(c.getValue()) !== null;
                  return (
                    <Table.Td key={c.id} onClick={(e) => { e.stopPropagation(); emit('select', { field: c.column.id, value: c.getValue() }); }}
                      style={{ textAlign: numeric ? 'right' : undefined, fontVariantNumeric: numeric ? 'tabular-nums' : undefined }}>
                      {cellText(c.getValue(), formats.get(c.column.id) ?? {}, locale)}
                    </Table.Td>
                  );
                })}
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </div>
      {pages > 1 && (
        <Group justify="space-between" gap="xs">
          <Text size="xs" style={{ color: theme.table.dimmed }}>{i18n.t('widget.tabela.linhas', { n: formatNumber(rows.length, { format: 'integer' }, locale) })}</Text>
          <Pagination size="sm" total={pages} value={page + 1} onChange={(p) => setPage(p - 1)}
            getItemProps={(p) => ({ 'aria-label': i18n.t('widget.tabela.pagina', { n: p }) })}
            getControlProps={(c) => ({ 'aria-label': i18n.t(c === 'previous' ? 'widget.tabela.anterior' : c === 'next' ? 'widget.tabela.proxima' : c === 'first' ? 'widget.tabela.primeira' : 'widget.tabela.ultima') })} />
        </Group>
      )}
    </Stack>
  );
}

export const dataTable = catalogWidget<DataTableProps>({
  type: 'data-table',
  category: 'table',
  icon: 'table',
  defaultSize: { grid: { w: 12, h: 14 }, canvas: { w: 560, h: 320 } },
  minSize: { grid: { w: 6, h: 8 }, canvas: { w: 240, h: 160 } },
  defaultProps: { pageSize: 10, sortable: true, striped: false },
  fields: [FIELD.title,
    { path: 'columns', label: 'widget.config.colunas', kind: 'custom', editor: 'table-columns' },
    { path: 'pageSize', label: 'widget.config.linhas-por-pagina', kind: 'number' },
    { path: 'sortable', label: 'widget.config.ordenavel', kind: 'boolean' },
    { path: 'striped', label: 'widget.config.listrada', kind: 'boolean' }],
  events: [SELECT_EVENT],
  render: DataTable,
});
