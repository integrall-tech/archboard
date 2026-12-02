// Widgets de telão (RFC-003, seção 4.1; add-free-canvas, tarefa 4.1): panel-title, frame e backdrop. Sem
// dados, nos dois modos de layout, numa categoria própria da biblioteca (ADR-004). Desenhados sem a moldura
// de cartão (estilo.ts, semMoldura).
import { Box, Group, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, catalogWidget } from '../comum/definir';
import { useNow } from '../conteudo/conteudo';
import { fundoCss } from '../../visualizador/canvas';

// panel-title -------------------------------------------------------------------------------------

export interface PanelTitleProps { title?: I18nText; subtitle?: I18nText; align?: 'left' | 'center' | 'right'; clock?: boolean }

function PanelTitle({ props, size, theme }: WidgetRenderProps<PanelTitleProps>) {
  const { i18n, locale } = useArchBoard();
  const now = useNow(false);
  const titulo = (props.title ? resolveText(props.title, i18n) : '');
  const subtitulo = (props.subtitle ? resolveText(props.subtitle, i18n) : '');
  const align = props.align ?? 'left';
  // O título ocupa a altura, sem passar da largura (com o relógio ao lado, sobra menos): grande no telão,
  // legível no cartão pequeno. Cada caractere ocupa cerca de 0,55 da fonte.
  const larguraTexto = size.width * (props.clock ? 0.68 : 0.94) - 32;
  const fonte = Math.round(Math.max(14, Math.min(size.height * (subtitulo ? 0.42 : 0.55), 96, larguraTexto / Math.max(6, titulo.length * 0.55))));
  const hora = new Intl.DateTimeFormat(locale, { hour: '2-digit', minute: '2-digit' }).format(now);
  return (
    <Group h="100%" px="md" wrap="nowrap" justify="space-between" style={{ fontFamily: theme.tokens.fontFamily, color: theme.tokens.text }}>
      <Stack gap={0} style={{ flex: 1, minWidth: 0, textAlign: align }}>
        <Text component="h2" fw={700} lh={1.1} m={0} truncate style={{ fontSize: fonte, color: theme.tokens.text }}>{titulo}</Text>
        {subtitulo && <Text lh={1.2} truncate style={{ fontSize: Math.max(12, Math.round(fonte * 0.42)), color: theme.tokens.dimmed }}>{subtitulo}</Text>}
      </Stack>
      {props.clock && (
        <time dateTime={now.toISOString()} style={{ fontSize: Math.round(fonte * 0.8), fontWeight: 600, fontVariantNumeric: 'tabular-nums', color: theme.tokens.text }}>
          {hora}
        </time>
      )}
    </Group>
  );
}

export const panelTitle = catalogWidget<PanelTitleProps>({
  type: 'panel-title', category: 'screen', icon: 'panel-title',
  defaultSize: { grid: { w: 24, h: 5 }, canvas: { w: 1840, h: 96 } },
  minSize: { grid: { w: 4, h: 2 }, canvas: { w: 200, h: 40 } },
  defaultProps: { title: '', align: 'left', clock: false },
  fields: [FIELD.title,
    { path: 'subtitle', label: 'widget.config.subtitulo', kind: 'text' },
    { path: 'align', label: 'widget.config.alinhamento', kind: 'select', options: [
      { value: 'left', label: 'widget.alinhamento.left' }, { value: 'center', label: 'widget.alinhamento.center' }, { value: 'right', label: 'widget.alinhamento.right' }] },
    { path: 'clock', label: 'widget.config.relogio', kind: 'boolean' }],
  render: PanelTitle,
});

// frame -------------------------------------------------------------------------------------------

export interface FrameProps { title?: I18nText; borderColor?: string; borderWidth?: number; radius?: number }

function Frame({ props, theme }: WidgetRenderProps<FrameProps>) {
  const { i18n } = useArchBoard();
  const titulo = (props.title ? resolveText(props.title, i18n) : '');
  const largura = props.borderWidth ?? 2;
  return (
    <Box h="100%" style={{ boxSizing: 'border-box', border: `${largura}px solid ${props.borderColor ?? theme.tokens.border}`,
      borderRadius: props.radius ?? 12, position: 'relative' }}>
      {titulo && (
        <Text size="sm" fw={600} style={{ position: 'absolute', top: 6, left: 12, color: theme.tokens.dimmed, fontFamily: theme.tokens.fontFamily }}>{titulo}</Text>
      )}
    </Box>
  );
}

export const frame = catalogWidget<FrameProps>({
  type: 'frame', category: 'screen', icon: 'frame',
  defaultSize: { grid: { w: 12, h: 12 }, canvas: { w: 920, h: 520 } },
  minSize: { grid: { w: 2, h: 2 }, canvas: { w: 40, h: 40 } },
  defaultProps: { borderWidth: 2, radius: 12 },
  fields: [FIELD.title,
    { path: 'borderColor', label: 'widget.config.cor-borda', kind: 'color' },
    { path: 'borderWidth', label: 'widget.config.espessura-borda', kind: 'number' },
    { path: 'radius', label: 'widget.config.arredondamento', kind: 'number' }],
  render: Frame,
});

// backdrop ----------------------------------------------------------------------------------------

/** Cor, ou gradiente linear `{ type: 'linear', angle, stops }` (RFC-003, seção 4.1). */
export type Preenchimento = string | { type: 'linear'; angle?: number; stops: string[] };
export interface BackdropProps { fill?: Preenchimento; opacity?: number }

function Backdrop({ props, theme }: WidgetRenderProps<BackdropProps>) {
  const opacidade = typeof props.opacity === 'number' ? Math.max(0, Math.min(1, props.opacity)) : 1;
  return <Box h="100%" aria-hidden style={{ background: fundoCss(props.fill) ?? theme.tokens.body, opacity: opacidade }} />;
}

export const backdrop = catalogWidget<BackdropProps>({
  type: 'backdrop', category: 'screen', icon: 'backdrop',
  defaultSize: { grid: { w: 24, h: 20 }, canvas: { w: 1920, h: 1080 } },
  minSize: { grid: { w: 1, h: 1 }, canvas: { w: 10, h: 10 } },
  defaultProps: { fill: { type: 'linear', angle: 135, stops: ['#0b1d2a', '#081318'] }, opacity: 1 },
  fields: [
    { path: 'fill', label: 'widget.config.preenchimento', kind: 'custom', editor: 'fill' },
    { path: 'opacity', label: 'widget.config.opacidade', kind: 'number' }],
  render: Backdrop,
});

export const telaoWidgets = [panelTitle, frame, backdrop] as const;
