// Estilo por widget (RFC-003, seção 4.1; spec viewer, "Estilo por widget"): cada chave de `style` só
// sobrescreve o que o painel define; chave ausente segue o tema.
import type { CSSProperties } from 'react';
import type { ResolvedTheme } from '../contrato/widget';
import type { DashboardWidgetStyle } from '../modelo';
import { chartTheme, tableTheme } from '../tema/grafico';

/** Cartão do widget na grade. */
export function cardStyle(theme: ResolvedTheme, style: DashboardWidgetStyle | undefined): CSSProperties {
  const s = style ?? {};
  return {
    background: s.background ?? theme.tokens.surface,
    border: `${s.borderWidth ?? 1}px solid ${s.borderColor ?? theme.tokens.border}`,
    borderRadius: s.radius ?? 8,
    padding: s.padding,
    color: s.textColor ?? theme.tokens.text,
    overflow: 'hidden',
    boxSizing: 'border-box',
  };
}

/** Tema do widget com a cor de texto própria, quando houver: gráficos e tabelas seguem a mesma cor. */
export function widgetTheme(theme: ResolvedTheme, style: DashboardWidgetStyle | undefined): ResolvedTheme {
  const text = style?.textColor;
  if (!text) return theme;
  const tokens = { ...theme.tokens, text };
  return { ...theme, tokens, chart: chartTheme(tokens, theme.palette), table: tableTheme(tokens) };
}
