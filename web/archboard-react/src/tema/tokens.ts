// Tokens do tema Mantine do hospedeiro (RFC-003, seção 6; ADR-020). Segue o mapeamento das variáveis
// CSS padrão do Mantine 9 (--mantine-color-text, -body, -dimmed, -default-border, -default-hover),
// para que gráficos e tabelas fiquem com as mesmas cores dos componentes do hospedeiro. Exceção: o texto
// secundário (dimmed) usa um tom mais forte que o do Mantine (gray-7 e dark-1 no lugar de gray-6 e
// dark-2), porque o do Mantine fica abaixo do contraste AA (4,5:1) exigido pela RFC-001 (tarefa 6.3).
import type { MantineTheme } from '@mantine/core';
import type { ThemeTokens } from '../contrato/widget';

const REM = 16;

/** Tamanho CSS do Mantine ("calc(0.75rem * var(--mantine-scale))", "12px", 12) em pixels. */
export function toPixels(size: unknown, scale = 1, fallback = 12): number {
  if (typeof size === 'number' && Number.isFinite(size)) return size;
  if (typeof size !== 'string') return fallback;
  const rem = /([\d.]+)\s*rem/.exec(size);
  if (rem) return Math.round(Number(rem[1]) * REM * (size.includes('--mantine-scale') ? scale : 1) * 100) / 100;
  const px = /([\d.]+)\s*px/.exec(size);
  return px ? Number(px[1]) : fallback;
}

function shade(theme: MantineTheme, color: string, index: number, fallback: string): string {
  const c = theme.colors[color];
  return (Array.isArray(c) ? c[index] : undefined) ?? fallback;
}

function primary(theme: MantineTheme, scheme: 'light' | 'dark'): string {
  const ps = theme.primaryShade;
  const index = typeof ps === 'number' ? ps : ps?.[scheme] ?? (scheme === 'dark' ? 8 : 6);
  return shade(theme, theme.primaryColor, index, '#228be6');
}

export function themeTokens(theme: MantineTheme, scheme: 'light' | 'dark'): ThemeTokens {
  const fontFamily = theme.fontFamily ?? 'sans-serif';
  const fontSize = toPixels(theme.fontSizes?.xs, theme.scale);
  if (scheme === 'dark') {
    return {
      fontFamily, fontSize,
      text: shade(theme, 'dark', 0, '#c9c9c9'),
      dimmed: shade(theme, 'dark', 1, '#b8b8b8'),
      border: shade(theme, 'dark', 4, '#424242'),
      grid: shade(theme, 'dark', 5, '#3b3b3b'),
      body: shade(theme, 'dark', 7, '#242424'),
      surface: shade(theme, 'dark', 6, '#2e2e2e'),
      hover: shade(theme, 'dark', 5, '#3b3b3b'),
      primary: primary(theme, 'dark'),
      positive: shade(theme, 'teal', 4, '#38d9a9'),
      negative: shade(theme, 'red', 5, '#ff6b6b'),
    };
  }
  return {
    fontFamily, fontSize,
    text: theme.black ?? '#000',
    dimmed: shade(theme, 'gray', 7, '#495057'),
    border: shade(theme, 'gray', 4, '#ced4da'),
    grid: shade(theme, 'gray', 2, '#e9ecef'),
    body: theme.white ?? '#fff',
    surface: theme.white ?? '#fff',
    hover: shade(theme, 'gray', 0, '#f8f9fa'),
    primary: primary(theme, 'light'),
    positive: shade(theme, 'teal', 9, '#087f5b'),
    negative: shade(theme, 'red', 9, '#c92a2a'),
  };
}
