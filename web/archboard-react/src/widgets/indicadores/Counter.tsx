// counter (RFC-003, seção 4.1): anima do valor anterior ao novo; parado com prefers-reduced-motion.
import { useEffect, useRef, useState } from 'react';
import { Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { aggregate, type Aggregate } from '../comum/agregar';
import { FIELD, catalogWidget, role } from '../comum/definir';
import { formatNumber, type NumberFormat } from '../comum/formato';
import { fieldOf, unitOf } from '../comum/papeis';
import { Titulo, headlineSize } from '../comum/Titulo';

export interface CounterProps {
  title?: I18nText;
  format?: NumberFormat;
  decimals?: number;
  aggregate?: Aggregate;
  durationMs?: number;
}

const reducedMotion = () => typeof window !== 'undefined' && typeof window.matchMedia === 'function'
  && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Número que anima até o alvo. O primeiro valor aparece sem animação. */
export function useAnimatedNumber(target: number | null, durationMs: number): number | null {
  const [shown, setShown] = useState(target);
  const from = useRef(target);
  useEffect(() => {
    const start = from.current;
    from.current = target;
    if (target === null || start === null || start === target || durationMs <= 0 || reducedMotion() || typeof requestAnimationFrame !== 'function') {
      setShown(target);
      return;
    }
    let frame = 0;
    const t0 = performance.now();
    const step = (now: number) => {
      const k = Math.min(1, (now - t0) / durationMs);
      const eased = 1 - (1 - k) ** 3;
      setShown(start + (target - start) * eased);
      if (k < 1) frame = requestAnimationFrame(step);
    };
    frame = requestAnimationFrame(step);
    return () => cancelAnimationFrame(frame);
  }, [target, durationMs]);
  return shown;
}

function Counter({ props, data, size, theme }: WidgetRenderProps<CounterProps>) {
  const { locale } = useArchBoard();
  const field = fieldOf(data, 'value');
  const value = aggregate(data.rows, field, props.aggregate ?? 'sum');
  const shown = useAnimatedNumber(value, props.durationMs ?? 600);
  const fmt = { format: props.format, decimals: props.decimals, unit: unitOf(data, field) };
  // Durante a animação o texto muda a cada quadro; o leitor de tela recebe só o valor final.
  const finalText = formatNumber(value, fmt, locale);
  const text = formatNumber(shown, fmt, locale);
  return (
    <Stack gap={4} justify="center" h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <Text aria-hidden fw={700} lh={1.1} style={{ color: theme.tokens.text, fontSize: headlineSize(finalText, size.width - 24, size.height - (props.title ? 48 : 24)), fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>
        {text}
      </Text>
      <span style={{ position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' }}>{finalText}</span>
    </Stack>
  );
}

export const counter = catalogWidget<CounterProps>({
  type: 'counter',
  category: 'indicator',
  icon: 'counter',
  defaultSize: { grid: { w: 6, h: 6 }, canvas: { w: 320, h: 160 } },
  minSize: { grid: { w: 3, h: 4 }, canvas: { w: 160, h: 90 } },
  defaultProps: { format: 'integer', aggregate: 'sum', durationMs: 600 },
  roles: [role('value', 'measure', true)],
  fields: [FIELD.title, FIELD.format, FIELD.decimals, FIELD.aggregate,
    { path: 'durationMs', label: 'widget.config.duracao', kind: 'number' }],
  acceptsStream: true,
  render: Counter,
});
