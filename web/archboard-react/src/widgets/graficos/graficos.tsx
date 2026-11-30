// Gráficos da v1 (RFC-003, seção 4.1; ADR-020): line, area, column, bar, stacked, grouped, pie,
// donut, radar, scatter, funnel e combo. Emitem `select` ao clicar num item e têm resumo acessível.
import { useMemo } from 'react';
import { Stack } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { ConfigField, DataContract, I18nText, WidgetDefinition, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, SELECT_EVENT, catalogWidget, role } from '../comum/definir';
import { formatNumber, type NumberFormat } from '../comum/formato';
import { Titulo } from '../comum/Titulo';
import { EChart, type ChartClick } from './EChart';
import { buildChart, type ChartType } from './opcoes';

export interface ChartWidgetProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  legend?: boolean | 'auto' | 'true' | 'false';
  labels?: boolean;
  smooth?: boolean;
  percent?: boolean;
  secondaryAxis?: boolean;
}

function grafico(type: ChartType) {
  return function Grafico({ props, data, size, theme, emit }: WidgetRenderProps<ChartWidgetProps>) {
    const { locale, i18n } = useArchBoard();
    const onBar = theme.scheme === 'dark' ? theme.tokens.body : '#ffffff';
    const built = useMemo(
      () => buildChart(type, props, data, { locale, targetLabel: i18n.t('widget.papel.target'), onBar, width: size.width }),
      [props, data, locale, i18n, onBar, size.width],
    );
    const title = props.title ? resolveText(props.title, i18n) : i18n.t(`widget.tipo.${type}`);
    const fmt = (v: number | undefined) => formatNumber(v ?? null, built.format, locale);
    const summary = i18n.t('widget.grafico.resumo', {
      title,
      n: built.count,
      max: fmt(built.values.length ? Math.max(...built.values) : undefined),
      min: fmt(built.values.length ? Math.min(...built.values) : undefined),
    });
    const onClick = (p: ChartClick) => {
      if (!built.selectField) return;
      emit('select', { field: built.selectField, value: type === 'scatter' ? p.seriesName : p.name });
    };
    const titleH = props.title ? 24 : 0;
    const width = Math.max(0, size.width - 16);
    const height = Math.max(0, size.height - titleH - 16);
    return (
      <Stack gap={0} h="100%" p={8}>
        <Titulo text={props.title} theme={theme} />
        <div role="img" aria-label={summary} data-chart={type}>
          {width > 0 && height > 0 && <EChart option={built.option} theme={theme.chart} width={width} height={height} onClick={onClick} />}
        </div>
      </Stack>
    );
  };
}

const LEGEND: ConfigField = {
  path: 'legend', label: 'widget.config.legenda', kind: 'select',
  options: [{ value: 'auto', label: 'widget.legenda.auto' }, { value: 'true', label: 'widget.legenda.true' }, { value: 'false', label: 'widget.legenda.false' }],
};
const LABELS: ConfigField = { path: 'labels', label: 'widget.config.rotulos', kind: 'boolean' };
const SMOOTH: ConfigField = { path: 'smooth', label: 'widget.config.suave', kind: 'boolean' };
const BASE = [FIELD.title, FIELD.format, FIELD.decimals, LEGEND];

const cartesianas: DataContract['roles'] = [role('category', 'dimension', true), role('value', 'measure', true, true), role('series', 'dimension', false)];

const def = (type: ChartType, icon: string, roles: DataContract['roles'], extra: ConfigField[]): WidgetDefinition<ChartWidgetProps> =>
  catalogWidget<ChartWidgetProps>({
    type,
    category: 'chart',
    icon,
    defaultSize: { grid: { w: 12, h: 12 }, canvas: { w: 480, h: 270 } },
    minSize: { grid: { w: 4, h: 6 }, canvas: { w: 200, h: 120 } },
    defaultProps: { format: 'number', legend: 'auto' },
    roles,
    fields: [...BASE, ...extra],
    events: [SELECT_EVENT],
    render: grafico(type),
  });

export const chartWidgets = [
  def('line', 'chart-line', cartesianas, [LABELS, SMOOTH]),
  def('area', 'chart-area', cartesianas, [LABELS, SMOOTH]),
  def('column', 'chart-column', cartesianas, [LABELS]),
  def('bar', 'chart-bar', [...cartesianas, role('target', 'measure', false)], [LABELS]),
  def('stacked', 'chart-stacked', cartesianas, [LABELS, { path: 'percent', label: 'widget.config.cem-por-cento', kind: 'boolean' }]),
  def('grouped', 'chart-grouped', cartesianas, [LABELS]),
  def('pie', 'chart-pie', [role('category', 'dimension', true), role('value', 'measure', true)], [LABELS]),
  def('donut', 'chart-donut', [role('category', 'dimension', true), role('value', 'measure', true)], [LABELS]),
  def('radar', 'chart-radar', [role('category', 'dimension', true), role('value', 'measure', true, true)], []),
  def('scatter', 'chart-scatter', [role('x', 'measure', true), role('y', 'measure', true), role('series', 'dimension', false)], []),
  def('funnel', 'chart-funnel', [role('category', 'dimension', true), role('value', 'measure', true)], [LABELS]),
  def('combo', 'chart-combo', [role('category', 'dimension', true), role('value', 'measure', false, true), role('line', 'measure', false, true)],
    [LABELS, SMOOTH, { path: 'secondaryAxis', label: 'widget.config.eixo-secundario', kind: 'boolean' }]),
] as const;
