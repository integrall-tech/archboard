// Tema resolvido do painel (RFC-003, seção 6; spec viewer, "Tema claro e escuro" e "Paletas
// categóricas"): esquema do painel ou do hospedeiro, paleta e temas de gráfico e tabela derivados do
// Mantine do hospedeiro (ADR-020).
import type { MantineTheme } from '@mantine/core';
import type { ResolvedTheme } from '../contrato/widget';
import type { DashboardTheme } from '../modelo';
import { chartTheme, tableTheme } from './grafico';
import { resolvePalette, type PaletteSet } from './paletas';
import { themeTokens } from './tokens';

export function resolveScheme(theme: DashboardTheme | undefined, hostScheme: 'light' | 'dark'): 'light' | 'dark' {
  const s = theme?.scheme;
  return s === 'light' || s === 'dark' ? s : hostScheme;
}

export function resolveTheme(
  theme: DashboardTheme | undefined,
  hostScheme: 'light' | 'dark',
  mantine: MantineTheme,
  palettes: PaletteSet = {},
): ResolvedTheme {
  const scheme = resolveScheme(theme, hostScheme);
  const palette = resolvePalette(typeof theme?.palette === 'string' ? theme.palette : undefined, scheme, palettes);
  const base = themeTokens(mantine, scheme);
  // Fundo do painel (RFC-003, seção 2): cor livre na grade; o formato do canvas livre vem no add-free-canvas.
  const tokens = typeof theme?.background === 'string' && theme.background ? { ...base, body: theme.background } : base;
  return { scheme, palette, chart: chartTheme(tokens, palette), table: tableTheme(tokens), tokens };
}
