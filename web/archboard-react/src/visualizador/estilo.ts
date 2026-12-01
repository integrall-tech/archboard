// Estilo por widget (RFC-003, seção 4.1; spec viewer, "Estilo por widget"): cada chave de `style` só
// sobrescreve o que o painel define; chave ausente segue o tema.
import type { CSSProperties } from 'react';
import type { ResolvedTheme } from '../contrato/widget';
import type { DashboardWidgetStyle } from '../modelo';
import { chartTheme, tableTheme } from '../tema/grafico';

/** Cartão do widget na grade. */
/** Widgets sem moldura de cartão: o `group` (ADR-022) e os de telão, que são o próprio fundo ou a moldura. */
const SEM_MOLDURA = new Set(['group', 'backdrop', 'frame', 'panel-title']);
export const semMoldura = (type: string) => SEM_MOLDURA.has(type);

export function cardStyle(theme: ResolvedTheme, style: DashboardWidgetStyle | undefined, frameless = false): CSSProperties {
  const s = style ?? {};
  // `group` não tem moldura (ADR-022): sem fundo nem borda, salvo se o estilo pedir.
  return {
    background: s.background ?? (frameless ? 'transparent' : theme.tokens.surface),
    border: `${s.borderWidth ?? (frameless ? 0 : 1)}px solid ${s.borderColor ?? theme.tokens.border}`,
    borderRadius: s.radius ?? 8,
    padding: s.padding,
    color: s.textColor ?? theme.tokens.text,
    overflow: 'hidden',
    boxSizing: 'border-box',
    height: '100%',
  };
}

/** Tema do widget com a cor de texto própria, quando houver: gráficos e tabelas seguem a mesma cor. */
export function widgetTheme(theme: ResolvedTheme, style: DashboardWidgetStyle | undefined): ResolvedTheme {
  const text = style?.textColor;
  if (!text) return theme;
  const tokens = { ...theme.tokens, text };
  return { ...theme, tokens, chart: chartTheme(tokens, theme.palette), table: tableTheme(tokens) };
}
