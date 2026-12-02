import { describe, expect, it } from 'vitest';
import { DEFAULT_THEME } from '@mantine/core';
import { BUILTIN_PALETTES, resolvePalette } from './paletas';
import { themeTokens } from './tokens';

// Contraste da WCAG 2.1 (luminância relativa).
const longo = (h: string) => (h.length === 4 ? `#${h[1]}${h[1]}${h[2]}${h[2]}${h[3]}${h[3]}` : h);
const luminancia = (cor: string) => {
  const hex = longo(cor);
  const [r, g, b] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((v) => (v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4));
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
};
const contraste = (a: string, b: string) => {
  const [x, y] = [luminancia(a), luminancia(b)].sort((p, q) => q - p);
  return (x! + 0.05) / (y! + 0.05);
};

describe('paletas embutidas', () => {
  it('são default (10), cool (8), warm (8), mono (6) e display (8), com as mesmas cores nos dois esquemas', () => {
    const tamanhos = Object.fromEntries(Object.entries(BUILTIN_PALETTES).map(([k, p]) => [k, [p.light.length, p.dark.length]]));
    expect(tamanhos).toEqual({ default: [10, 10], cool: [8, 8], warm: [8, 8], mono: [6, 6], display: [8, 8] });
  });

  // Paleta de telão (RFC-003, seção 6): alto contraste sobre o fundo escuro do telão.
  it('display tem contraste de pelo menos 3:1 com o fundo de telão #081318', () => {
    for (const cor of BUILTIN_PALETTES.display!.dark) expect(contraste(cor, '#081318'), cor).toBeGreaterThanOrEqual(3);
  });

  it.each(['light', 'dark'] as const)('toda cor tem contraste de pelo menos 3:1 com o fundo padrão (%s)', (scheme) => {
    const fundo = themeTokens(DEFAULT_THEME, scheme).body;
    for (const [nome, p] of Object.entries(BUILTIN_PALETTES)) {
      for (const cor of p[scheme]) {
        expect(contraste(cor, fundo), `${nome} ${cor} sobre ${fundo}`).toBeGreaterThanOrEqual(3);
      }
      expect(new Set(p[scheme]).size, `${nome} sem cor repetida`).toBe(p[scheme].length);
    }
  });
});

describe('resolvePalette', () => {
  const vendax = { light: ['#123456', '#654321'], dark: ['#abcdef', '#fedcba'] };

  // Cenário: Paleta do tenant.
  it('usa a paleta do hospedeiro no esquema em vigor', () => {
    expect(resolvePalette('vendax', 'light', { vendax })).toEqual(vendax.light);
    expect(resolvePalette('vendax', 'dark', { vendax })).toEqual(vendax.dark);
  });

  it('a paleta do hospedeiro substitui a embutida de mesmo identificador', () => {
    expect(resolvePalette('cool', 'light', { cool: vendax })).toEqual(vendax.light);
  });

  // Cenário: Paleta desconhecida.
  it('identificador desconhecido, ausente ou paleta sem cores usam a default', () => {
    const padrao = BUILTIN_PALETTES.default!.light;
    expect(resolvePalette('nao-existe', 'light')).toEqual(padrao);
    expect(resolvePalette(undefined, 'light')).toEqual(padrao);
    expect(resolvePalette('toString', 'light')).toEqual(padrao);
    expect(resolvePalette('vazia', 'light', { vazia: { light: [], dark: [] } })).toEqual(padrao);
  });
});
