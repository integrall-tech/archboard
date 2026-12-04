import { describe, expect, it } from 'vitest';
import { hrefDe, lerRota } from './rotas';

describe('rotas por fragmento', () => {
  it('lê e escreve as rotas, com padrão na lista de painéis', () => {
    expect(lerRota('')).toEqual({ tela: 'paineis' });
    expect(lerRota('#/editor/p%201')).toEqual({ tela: 'editor', id: 'p 1' });
    expect(lerRota('#/publicacao/r1')).toEqual({ tela: 'publicacao', id: 'r1' });
    expect(lerRota('#/templates')).toEqual({ tela: 'templates' });
    expect(lerRota('#/usuarios')).toEqual({ tela: 'usuarios' });
    expect(lerRota('#/editor')).toEqual({ tela: 'paineis' });
    expect(lerRota('#/qualquer')).toEqual({ tela: 'paineis' });
    expect(hrefDe({ tela: 'editor', id: 'p 1' })).toBe('#/editor/p%201');
    expect(hrefDe({ tela: 'datasets' })).toBe('#/datasets');
  });
});
