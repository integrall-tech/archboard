// gauge e ring-progress (RFC-003, seção 4.1): percentual de value sobre target ou max.
import { Center, RingProgress, SemiCircleProgress, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { aggregate, type Aggregate } from '../comum/agregar';
import { FIELD, catalogWidget, role } from '../comum/definir';
import { formatNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo } from '../comum/Titulo';

export interface ProgressProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  aggregate?: Aggregate;
  /** Usado quando não há `target`. Padrão 100. */
  max?: number;
}

interface Leitura {
  percent: number | null;
  percentText: string;
  targetText: string | null;
}

function useLeitura(props: ProgressProps, data: WidgetRenderProps<ProgressProps>['data']): Leitura {
  const { locale, i18n } = useArchBoard();
  const mode = props.aggregate ?? 'sum';
  const valueField = fieldOf(data, 'value');
  const targetField = fieldOf(data, 'target');
  const value = aggregate(data.rows, valueField, mode);
  const target = aggregate(data.rows, targetField, mode);
  const max = target ?? (typeof props.max === 'number' ? props.max : 100);
  const percent = value !== null && max !== 0 ? (value / max) * 100 : null;
  const percentText = formatNumber(percent, { format: 'percent', decimals: undefined }, locale);
  const targetText = target !== null
    ? i18n.t('widget.meta.da-meta', { target: formatNumber(target, { format: props.format, decimals: props.decimals, unit: unitOf(data, targetField) }, locale) })
    : null;
  return { percent, percentText, targetText };
}

const clamp = (p: number | null) => Math.max(0, Math.min(100, p ?? 0));

function Gauge({ props, data, size, theme }: WidgetRenderProps<ProgressProps>) {
  const l = useLeitura(props, data);
  const titleH = props.title ? 24 : 0;
  // O meio círculo mede metade da largura de altura; o resto é título, valor e meta.
  const arc = Math.max(60, Math.min(size.width - 24, (size.height - titleH - 110) * 1.8));
  return (
    <Stack gap={4} align="center" justify="center" h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <SemiCircleProgress aria-hidden value={clamp(l.percent)} size={arc} thickness={Math.max(8, arc * 0.09)}
        filledSegmentColor={theme.palette[0]} emptySegmentColor={theme.tokens.grid} transitionDuration={0} />
      <Text fw={700} lh={1.1} style={{ color: theme.tokens.text, fontSize: Math.max(16, Math.min(32, arc / 6)), fontVariantNumeric: 'tabular-nums' }}>{l.percentText}</Text>
      {l.targetText && <Text size="sm" style={{ color: theme.tokens.dimmed }}>{l.targetText}</Text>}
    </Stack>
  );
}

function Ring({ props, data, size, theme }: WidgetRenderProps<ProgressProps>) {
  const l = useLeitura(props, data);
  const titleH = props.title ? 24 : 0;
  const ring = Math.max(60, Math.min(size.width - 24, size.height - titleH - (l.targetText ? 28 : 0) - 24));
  return (
    <Stack gap={4} align="center" justify="center" h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <RingProgress size={ring} thickness={Math.max(6, ring * 0.1)} roundCaps rootColor={theme.tokens.grid}
        sections={[{ value: clamp(l.percent), color: theme.palette[0] ?? theme.tokens.primary }]}
        label={<Center><Text fw={700} style={{ color: theme.tokens.text, fontSize: Math.max(14, ring / 7), fontVariantNumeric: 'tabular-nums' }}>{l.percentText}</Text></Center>} />
      {l.targetText && <Text size="sm" style={{ color: theme.tokens.dimmed }}>{l.targetText}</Text>}
    </Stack>
  );
}

const comum = {
  category: 'indicator' as const,
  defaultProps: { format: 'number' as NumberFormat, aggregate: 'sum' as Aggregate },
  roles: [role('value', 'measure', true), role('target', 'measure', false)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals, FIELD.aggregate, { path: 'max', label: 'widget.config.maximo', kind: 'number' as const }],
};

export const gauge = catalogWidget<ProgressProps>({
  ...comum, type: 'gauge', icon: 'gauge',
  defaultSize: { grid: { w: 6, h: 9 }, canvas: { w: 320, h: 240 } },
  minSize: { grid: { w: 4, h: 6 }, canvas: { w: 160, h: 120 } },
  render: Gauge,
});

export const ringProgress = catalogWidget<ProgressProps>({
  ...comum, type: 'ring-progress', icon: 'ring',
  defaultSize: { grid: { w: 6, h: 9 }, canvas: { w: 240, h: 240 } },
  minSize: { grid: { w: 4, h: 6 }, canvas: { w: 120, h: 120 } },
  render: Ring,
});
