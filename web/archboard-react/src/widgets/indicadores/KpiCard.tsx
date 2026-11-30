// kpi-card (RFC-003, seção 4.1; spec widgets, "Comparação no cartão de KPI").
import { Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { aggregate, type Aggregate } from '../comum/agregar';
import { FIELD, catalogWidget, role } from '../comum/definir';
import { formatNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo, headlineSize } from '../comum/Titulo';

export interface KpiCardProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  aggregate?: Aggregate;
  compareLabel?: I18nText;
  positiveIsGood?: boolean;
}

/** Variação do valor sobre a comparação: em % ou, com `percent`, em pontos percentuais. */
export function variation(value: number, compare: number, percentPoints: boolean): number | null {
  if (percentPoints) return value - compare;
  if (compare === 0) return null;
  return ((value - compare) / Math.abs(compare)) * 100;
}

function KpiCard({ props, data, size, theme }: WidgetRenderProps<KpiCardProps>) {
  const { locale, i18n } = useArchBoard();
  const valueField = fieldOf(data, 'value');
  const compareField = fieldOf(data, 'compare');
  const mode = props.aggregate ?? 'sum';
  const value = aggregate(data.rows, valueField, mode);
  const compare = aggregate(data.rows, compareField, mode);
  const fmt = { format: props.format, decimals: props.decimals, unit: unitOf(data, valueField) };
  const text = formatNumber(value, fmt, locale);

  const isPp = props.format === 'percent';
  const delta = value !== null && compare !== null ? variation(value, compare, isPp) : null;
  let deltaText: string | null = null;
  let color = theme.tokens.dimmed;
  if (delta !== null) {
    const rounded = Math.round(Math.abs(delta) * 10) / 10;
    const amount = isPp
      ? i18n.t('widget.kpi.pp', { n: formatNumber(rounded, { decimals: 1 }, locale) })
      : formatNumber(rounded, { format: 'percent', decimals: 1 }, locale);
    const up = delta > 0 && rounded > 0;
    const down = delta < 0 && rounded > 0;
    const arrow = up ? '▲ ' : down ? '▼ ' : '';
    const label = props.compareLabel ? ` ${resolveText(props.compareLabel, i18n)}` : '';
    deltaText = `${arrow}${amount}${label}`;
    const good = props.positiveIsGood !== false;
    if (up || down) color = up === good ? theme.tokens.positive : theme.tokens.negative;
  }

  const titleH = props.title ? 24 : 0;
  const deltaH = deltaText ? 22 : 0;
  return (
    <Stack gap={4} justify="center" h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <Text fw={700} lh={1.1} style={{ color: theme.tokens.text, fontSize: headlineSize(text, size.width - 24, size.height - titleH - deltaH - 24), fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>
        {text}
      </Text>
      {deltaText && <Text size="sm" fw={500} style={{ color }}>{deltaText}</Text>}
    </Stack>
  );
}

export const kpiCard = catalogWidget<KpiCardProps>({
  type: 'kpi-card',
  category: 'indicator',
  icon: 'number',
  defaultSize: { grid: { w: 6, h: 6 }, canvas: { w: 320, h: 160 } },
  minSize: { grid: { w: 3, h: 4 }, canvas: { w: 160, h: 90 } },
  defaultProps: { format: 'number', aggregate: 'sum', positiveIsGood: true },
  roles: [role('value', 'measure', true), role('compare', 'measure', false)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals, FIELD.aggregate,
    { path: 'compareLabel', label: 'widget.config.texto-comparacao', kind: 'text' },
    { path: 'positiveIsGood', label: 'widget.config.alta-e-boa', kind: 'boolean' }],
  render: KpiCard,
});
