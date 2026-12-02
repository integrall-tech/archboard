// Paletas categóricas (RFC-003, seção 6.1; spec viewer, "Paletas categóricas"). Cores do ArchBoard,
// com contraste de pelo menos 3:1 com o fundo padrão do Mantine em cada esquema (WCAG 2.1, 1.4.11).

/** Cores de uma paleta para cada esquema. */
export interface Palette {
  light: readonly string[];
  dark: readonly string[];
}

/** Paletas informadas pelo hospedeiro, por identificador (as do tenant, `theme.palettes`). */
export type PaletteSet = Readonly<Record<string, Palette>>;

export const DEFAULT_PALETTE = 'default';

export const BUILTIN_PALETTES: PaletteSet = {
  default: {
    light: ['#1d6fb8', '#d1550f', '#2f8a4a', '#8e3fb0', '#c2285f', '#0f7c8a', '#9a6200', '#5446c9', '#5d7a12', '#6b6f76'],
    dark: ['#5aa9ec', '#f08a4b', '#5cc27a', '#c58ae6', '#f07aa0', '#3fc1cf', '#e0aa3e', '#9a92f2', '#a8cc4e', '#a9adb4'],
  },
  cool: {
    light: ['#1b5fa8', '#0e7f86', '#2d7d4f', '#5a46c2', '#2f6c8f', '#4b7a1f', '#7140a8', '#16697a'],
    dark: ['#62a8ee', '#3fc4c9', '#61c28b', '#9d8ff0', '#6fb4dc', '#9ccf5c', '#bb8ae8', '#4fbcd0'],
  },
  warm: {
    light: ['#c2410c', '#b4231f', '#a15c00', '#be185d', '#8f4a1c', '#b45309', '#9f1d4f', '#7c5a14'],
    dark: ['#f2884e', '#f2716b', '#e6a93a', '#f27aa9', '#d99a6c', '#f0b44a', '#e9799f', '#d4b66a'],
  },
  // Telão (RFC-003, seção 6): cores vivas, de alto contraste sobre fundo escuro (#081318); no claro, as da default.
  display: {
    light: ['#1d6fb8', '#d1550f', '#2f8a4a', '#8e3fb0', '#c2285f', '#0f7c8a', '#9a6200', '#5446c9'],
    dark: ['#3ba7ff', '#ffb547', '#4cd98f', '#ff6b8b', '#b48cff', '#34d3e0', '#f5e14a', '#ff8f4d'],
  },
  // Tons de uma cor, alternando escuro e claro para que séries vizinhas se distingam.
  mono: {
    light: ['#0b3a6b', '#3a7cc0', '#14518f', '#5a6f87', '#1e66b0', '#2b4a6b'],
    dark: ['#cfe2f7', '#4f8fd8', '#a3c8ef', '#6c8fb5', '#76abe6', '#9db0c6'],
  },
};

/**
 * Cores da paleta no esquema. A do hospedeiro substitui a embutida de mesmo identificador; identificador
 * desconhecido (ou paleta sem cores no esquema) usa a `default`, sem erro.
 */
export function resolvePalette(id: string | undefined, scheme: 'light' | 'dark', host: PaletteSet = {}): readonly string[] {
  const key = id ?? DEFAULT_PALETTE;
  const own = (p: PaletteSet) => (Object.prototype.hasOwnProperty.call(p, key) ? p[key] : undefined);
  const colors = (own(host) ?? own(BUILTIN_PALETTES))?.[scheme];
  if (Array.isArray(colors) && colors.length > 0 && colors.every((c) => typeof c === 'string')) return colors;
  return BUILTIN_PALETTES[DEFAULT_PALETTE]![scheme];
}
