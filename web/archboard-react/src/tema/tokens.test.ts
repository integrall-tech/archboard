import { describe, expect, it } from 'vitest';
import { createTheme, DEFAULT_THEME, mergeMantineTheme } from '@mantine/core';
import { themeTokens, toPixels } from './tokens';

describe('themeTokens', () => {
  it('segue as variáveis padrão do Mantine em cada esquema', () => {
    expect(themeTokens(DEFAULT_THEME, 'light')).toMatchObject({
      text: '#000', dimmed: DEFAULT_THEME.colors.gray[7], border: DEFAULT_THEME.colors.gray[4], body: '#fff', fontSize: 12,
    });
    expect(themeTokens(DEFAULT_THEME, 'dark')).toMatchObject({
      text: DEFAULT_THEME.colors.dark[0], dimmed: DEFAULT_THEME.colors.dark[1], border: DEFAULT_THEME.colors.dark[4],
      body: DEFAULT_THEME.colors.dark[7],
    });
  });

  // Cenário: Gráfico no tema do hospedeiro.
  it('usa a fonte, as cores e a escala do tema do hospedeiro', () => {
    const roxo = ['#f5f0ff', '#e6dcff', '#cbb6ff', '#ae8cff', '#9568ff', '#8651ff', '#7d44ff', '#6b36e4', '#5f2fcc', '#5226b4'] as const;
    const tema = mergeMantineTheme(DEFAULT_THEME, createTheme({
      fontFamily: 'Inter, sans-serif', black: '#101820', primaryColor: 'roxo', colors: { roxo }, scale: 1.25,
    }));
    const t = themeTokens(tema, 'light');
    expect(t).toMatchObject({ fontFamily: 'Inter, sans-serif', text: '#101820', primary: roxo[6], fontSize: 15 });
  });
});

describe('toPixels', () => {
  it('converte rem com escala, px e número', () => {
    expect(toPixels('calc(0.75rem * var(--mantine-scale))', 1)).toBe(12);
    expect(toPixels('calc(0.875rem * var(--mantine-scale))', 2)).toBe(28);
    expect(toPixels('14px')).toBe(14);
    expect(toPixels(13)).toBe(13);
    expect(toPixels(undefined)).toBe(12);
  });
});

describe('fundo do painel', () => {
  it('theme.background em cor vira o fundo do painel; ausente, o do esquema', async () => {
    const { resolveTheme } = await import('./resolver');
    expect(resolveTheme({ background: '#fff8e1' }, 'light', DEFAULT_THEME).tokens.body).toBe('#fff8e1');
    expect(resolveTheme({}, 'light', DEFAULT_THEME).tokens.body).toBe('#fff');
  });
});
