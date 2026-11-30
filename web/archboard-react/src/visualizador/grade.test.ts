import { describe, expect, it } from 'vitest';
import { breakpointFor, buildGrid, STACK } from './grade';
import type { DashboardWidget } from '../modelo';

const w = (id: string, placement: DashboardWidget['placement'], extra: Partial<DashboardWidget> = {}): DashboardWidget =>
  ({ id, type: 't', typeVersion: 1, placement, ...extra });

const layout = { mode: 'grid' as const, columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200, md: 996, sm: 768, xs: 480 } };

describe('grade por breakpoint (tarefa 3.1)', () => {
  it('usa o placement do breakpoint e, sem ele, o do maior mais próximo', () => {
    const g = buildGrid(layout, [
      w('a', { lg: { x: 0, y: 0, w: 6, h: 6 }, sm: { x: 0, y: 0, w: 24, h: 6 } }),
      w('b', { md: { x: 12, y: 0, w: 12, h: 8 } }),
    ]);
    expect(g.layouts.md.find((i) => i.i === 'a')).toMatchObject({ x: 0, w: 6 });
    expect(g.layouts.xs.find((i) => i.i === 'a')).toMatchObject({ w: 24 });
    // Sem maior, o menor mais próximo.
    expect(g.layouts.lg.find((i) => i.i === 'b')).toMatchObject({ x: 12, w: 12, h: 8 });
    expect(g.layouts.xs.find((i) => i.i === 'b')).toMatchObject({ x: 12, w: 12 });
  });

  // Cenário: Tela de celular.
  it('abaixo do xs, uma coluna na ordem de leitura do layout maior', () => {
    const g = buildGrid(layout, [
      w('direita', { lg: { x: 12, y: 0, w: 12, h: 4 } }),
      w('baixo', { lg: { x: 0, y: 10, w: 24, h: 3 } }),
      w('esquerda', { lg: { x: 0, y: 0, w: 12, h: 5 } }),
    ]);
    expect(g.cols[STACK]).toBe(1);
    expect(g.layouts[STACK]).toEqual([
      { i: 'esquerda', x: 0, y: 0, w: 1, h: 5, static: true },
      { i: 'direita', x: 0, y: 5, w: 1, h: 4, static: true },
      { i: 'baixo', x: 0, y: 9, w: 1, h: 3, static: true },
    ]);
    expect(breakpointFor(479, g)).toBe(STACK);
    expect(breakpointFor(480, g)).toBe('xs');
    expect(breakpointFor(1200, g)).toBe('lg');
  });

  it('oculta widgets hidden, contém a largura nas colunas e usa os padrões', () => {
    const g = buildGrid({ mode: 'grid' }, [
      w('largo', { lg: { x: 20, y: 0, w: 40, h: 2 } }),
      w('oculto', { lg: { x: 0, y: 0, w: 2, h: 2 } }, { hidden: true }),
    ]);
    expect(g.layouts.lg).toEqual([{ i: 'largo', x: 0, y: 0, w: 24, h: 2, static: true }]);
    expect(g.breakpoints).toMatchObject({ lg: 1200, xs: 480, [STACK]: 0 });
    expect([g.rowHeight, g.gap]).toEqual([16, 8]);
  });
});
