// goal-bar (RFC-003, seção 4.1): barra de zero até `target`, com uma marca em `expected`, na mesma escala.
import { Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { aggregate, type Aggregate } from '../comum/agregar';
import { FIELD, catalogWidget, role } from '../comum/definir';
import { formatNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo, headlineSize } from '../comum/Titulo';

export interface GoalBarProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  aggregate?: Aggregate;
}

const clamp = (p: number) => Math.max(0, Math.min(100, p));

function GoalBar({ props, data, size, theme }: WidgetRenderProps<GoalBarProps>) {
  const { locale, i18n } = useArchBoard();
  const mode = props.aggregate ?? 'sum';
  const targetField = fieldOf(data, 'target');
  const target = aggregate(data.rows, targetField, mode);
  const percentOf = (key: string) => {
    const v = aggregate(data.rows, fieldOf(data, key), mode);
    return v !== null && target !== null && target > 0 ? (v * 100) / target : null;
  };
  const percent = percentOf('value');
  const expected = percentOf('expected');
  const asPercent = (p: number | null) => formatNumber(p, { format: 'percent' }, locale);

  const percentText = asPercent(percent);
  const expectedText = expected === null ? null : i18n.t('widget.meta.esperado', { percent: asPercent(expected) });
  const targetText = target === null ? null
    : i18n.t('widget.meta.da-meta', { target: formatNumber(target, { format: props.format, decimals: props.decimals, unit: unitOf(data, targetField) }, locale) });

  const height = size.height - (props.title ? 24 : 0);
  const bar = Math.round(Math.max(10, Math.min(28, height * 0.14)));
  return (
    <Stack gap={4} h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <Stack gap={bar / 2} justify="center" style={{ flex: 1, minHeight: 0 }}
        role="img" aria-label={[percentText, targetText, expectedText].filter(Boolean).join(', ')}>
        <div style={{ display: 'flex', alignItems: 'baseline', justifyContent: 'space-between', flexWrap: 'wrap', columnGap: 12 }}>
          <Text fw={700} lh={1.1} style={{ color: theme.tokens.text, fontSize: Math.min(48, headlineSize(percentText, size.width / 2, height)), fontVariantNumeric: 'tabular-nums' }}>{percentText}</Text>
          {expectedText && <Text size="sm" style={{ color: theme.tokens.dimmed, fontVariantNumeric: 'tabular-nums' }}>{expectedText}</Text>}
        </div>
        <div style={{ position: 'relative', height: bar, borderRadius: bar / 2, background: theme.tokens.grid, flexShrink: 0 }}>
          <div data-part="fill" style={{ height: '100%', borderRadius: bar / 2, width: `${clamp(percent ?? 0)}%`, background: theme.palette[0] ?? theme.tokens.primary }} />
          {expected !== null && (
            <div data-part="expected" style={{ position: 'absolute', top: -5, bottom: -5, width: 3, marginLeft: -1.5, left: `${clamp(expected)}%`, background: theme.tokens.text }} />
          )}
        </div>
        {targetText && <Text size="sm" style={{ color: theme.tokens.dimmed }}>{targetText}</Text>}
      </Stack>
    </Stack>
  );
}

export const goalBar = catalogWidget<GoalBarProps>({
  type: 'goal-bar',
  category: 'indicator',
  icon: 'goal-bar',
  defaultSize: { grid: { w: 12, h: 6 }, canvas: { w: 480, h: 180 } },
  minSize: { grid: { w: 4, h: 4 }, canvas: { w: 200, h: 110 } },
  defaultProps: { format: 'number', aggregate: 'sum' },
  roles: [role('value', 'measure', true), role('target', 'measure', true), role('expected', 'measure', false)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals, FIELD.aggregate],
  render: GoalBar,
});
