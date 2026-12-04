// Conteúdo da v1 (RFC-003, seção 4.1): rich-text, date-time e marquee. Sem dataset. O `image` fica em Imagem.tsx.
import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { ActionIcon, Box, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, catalogWidget } from '../comum/definir';
import { Titulo } from '../comum/Titulo';
import { Markdown } from './markdown';

const reducedMotion = () => typeof window !== 'undefined' && typeof window.matchMedia === 'function'
  && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

// rich-text ---------------------------------------------------------------------------------------

export interface RichTextProps { title?: I18nText; content?: I18nText }

function RichText({ props, theme }: WidgetRenderProps<RichTextProps>) {
  const { i18n } = useArchBoard();
  const source = props.content ? resolveText(props.content, i18n) : '';
  return (
    <Stack gap={4} h="100%" p="sm" style={{ overflow: 'auto', color: theme.tokens.text, fontFamily: theme.tokens.fontFamily, fontSize: theme.tokens.fontSize + 2, lineHeight: 1.5 }}>
      <Titulo text={props.title} theme={theme} />
      <div><Markdown source={source} /></div>
    </Stack>
  );
}

// date-time ---------------------------------------------------------------------------------------

export interface DateTimeProps { title?: I18nText; display?: 'date' | 'time' | 'datetime'; seconds?: boolean }

/** Hora atual, atualizada a cada segundo ou na virada de cada minuto. */
export function useNow(seconds: boolean): Date {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout>;
    const tick = () => {
      const d = new Date();
      setNow(d);
      const wait = seconds ? 1000 - d.getMilliseconds() : 60000 - (d.getSeconds() * 1000 + d.getMilliseconds());
      timer = setTimeout(tick, Math.max(50, wait));
    };
    tick();
    return () => clearTimeout(timer);
  }, [seconds]);
  return now;
}

function DateTime({ props, size, theme }: WidgetRenderProps<DateTimeProps>) {
  const { locale } = useArchBoard();
  const display = props.display ?? 'datetime';
  const now = useNow(props.seconds === true);
  const date = new Intl.DateTimeFormat(locale, { dateStyle: 'full' }).format(now);
  const time = new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit', ...(props.seconds ? { second: '2-digit' } : {}) }).format(now);
  const big = display === 'date' ? date : time;
  const fontSize = Math.round(Math.max(14, Math.min(size.height * (display === 'datetime' ? 0.3 : 0.4), size.width / Math.max(4, big.length * 0.6), 72)));
  return (
    <Stack gap={2} justify="center" align="center" h="100%" p="sm" style={{ fontFamily: theme.tokens.fontFamily }}>
      <Titulo text={props.title} theme={theme} />
      <time dateTime={now.toISOString()} style={{ display: 'contents' }}>
        <Text fw={700} lh={1.1} ta="center" style={{ color: theme.tokens.text, fontSize, fontVariantNumeric: 'tabular-nums' }}>{big}</Text>
        {display === 'datetime' && <Text size="sm" ta="center" style={{ color: theme.tokens.dimmed }}>{date}</Text>}
      </time>
    </Stack>
  );
}

// marquee -----------------------------------------------------------------------------------------

export interface MarqueeProps { text?: I18nText; speed?: number }

function Marquee({ props, size, theme }: WidgetRenderProps<MarqueeProps>) {
  const { i18n } = useArchBoard();
  const text = props.text ? resolveText(props.text, i18n) : '';
  const speed = Math.max(5, props.speed ?? 60);
  const still = reducedMotion();
  const track = useRef<HTMLDivElement>(null);
  const anim = useRef<Animation | null>(null);
  const [paused, setPaused] = useState(false);

  useLayoutEffect(() => {
    const el = track.current;
    if (still || !el || typeof el.animate !== 'function') return;
    const textWidth = el.scrollWidth;
    const distance = size.width + textWidth;
    const a = el.animate([{ transform: `translateX(${size.width}px)` }, { transform: `translateX(${-textWidth}px)` }],
      { duration: (distance / speed) * 1000, iterations: Infinity });
    // Cancelar rejeita `finished`; a rejeição é esperada.
    a.finished?.catch(() => {});
    anim.current = a;
    return () => { a.cancel(); anim.current = null; };
  }, [still, text, speed, size.width]);

  useEffect(() => {
    if (paused) anim.current?.pause(); else anim.current?.play();
  }, [paused]);

  const style = { color: theme.tokens.text, fontFamily: theme.tokens.fontFamily, fontSize: Math.max(14, Math.min(size.height * 0.45, 48)) };
  // Parado (prefers-reduced-motion): o texto inteiro, com quebra de linha.
  if (still) return <Box p="sm" h="100%" style={{ ...style, display: 'flex', alignItems: 'center', overflow: 'auto' }}>{text}</Box>;
  return (
    <Box h="100%" style={{ ...style, position: 'relative', overflow: 'hidden', display: 'flex', alignItems: 'center' }}>
      <div ref={track} style={{ whiteSpace: 'nowrap', willChange: 'transform' }}>{text}</div>
      {/* WCAG 2.2.2: conteúdo em movimento precisa poder ser pausado. */}
      <ActionIcon variant="subtle" size="sm" onClick={() => setPaused((p) => !p)} aria-pressed={paused}
        aria-label={i18n.t(paused ? 'widget.letreiro.continuar' : 'widget.letreiro.pausar')}
        style={{ position: 'absolute', right: 4, bottom: 4, color: theme.tokens.dimmed }}>
        <span aria-hidden>{paused ? '▶' : '❚❚'}</span>
      </ActionIcon>
    </Box>
  );
}

export const richText = catalogWidget<RichTextProps>({
  type: 'rich-text', category: 'content', icon: 'text',
  defaultSize: { grid: { w: 8, h: 8 }, canvas: { w: 400, h: 200 } },
  minSize: { grid: { w: 2, h: 2 }, canvas: { w: 80, h: 40 } },
  defaultProps: { content: '' },
  fields: [FIELD.title, { path: 'content', label: 'widget.config.conteudo', kind: 'text' }],
  render: RichText,
});

export const dateTime = catalogWidget<DateTimeProps>({
  type: 'date-time', category: 'content', icon: 'clock',
  defaultSize: { grid: { w: 6, h: 6 }, canvas: { w: 320, h: 160 } },
  minSize: { grid: { w: 3, h: 3 }, canvas: { w: 120, h: 60 } },
  defaultProps: { display: 'datetime', seconds: false },
  fields: [FIELD.title,
    { path: 'display', label: 'widget.config.exibir', kind: 'select', options: [
      { value: 'date', label: 'widget.data-hora.date' }, { value: 'time', label: 'widget.data-hora.time' }, { value: 'datetime', label: 'widget.data-hora.datetime' }] },
    { path: 'seconds', label: 'widget.config.segundos', kind: 'boolean' }],
  render: DateTime,
});

export const marquee = catalogWidget<MarqueeProps>({
  type: 'marquee', category: 'content', icon: 'marquee',
  defaultSize: { grid: { w: 24, h: 3 }, canvas: { w: 1920, h: 80 } },
  minSize: { grid: { w: 4, h: 2 }, canvas: { w: 200, h: 40 } },
  defaultProps: { text: '', speed: 60 },
  fields: [{ path: 'text', label: 'widget.config.texto', kind: 'text' }, { path: 'speed', label: 'widget.config.velocidade', kind: 'number' }],
  render: Marquee,
});
