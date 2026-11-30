import { describe, expect, it } from 'vitest';
import { builtinWidgets } from '../registro/catalogo';
import type { Dashboard } from '../modelo';
import { bottomRow, enabledTypes, newWidget, nextWidgetId } from './novoWidget';

const kpi = builtinWidgets.find((d) => d.type === 'kpi-card')!;
const doc: Dashboard = {
  schemaVersion: 1, name: 'x', layout: { mode: 'grid' },
  widgets: [
    { id: 'kpi-card-1', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 }, xs: { x: 0, y: 0, w: 24, h: 6 } } },
    { id: 'line-1', type: 'line', typeVersion: 1, placement: { lg: { x: 6, y: 2, w: 12, h: 10 } } },
    { id: 'filho', type: 'kpi-card', typeVersion: 1, parent: { id: 'x' }, placement: { lg: { x: 0, y: 50, w: 6, h: 6 } } },
  ],
};

describe('widget novo', () => {
  it('id livre por tipo', () => {
    expect(nextWidgetId(doc, 'kpi-card')).toBe('kpi-card-2');
    expect(nextWidgetId(doc, 'gauge')).toBe('gauge-1');
  });

  it('fim da grade por breakpoint, sem contar filhos de estrutura', () => {
    expect(bottomRow(doc, 'lg')).toBe(12);
    expect(bottomRow(doc, 'xs')).toBe(12);
  });

  // Cenário: Novo widget — tamanho padrão da definição.
  it('tamanho padrão, posição do soltar e limites da grade', () => {
    const w = newWidget(doc, kpi, { breakpoint: 'lg', at: { x: 22, y: 3 }, columns: 24 });
    expect(w).toMatchObject({ id: 'kpi-card-2', type: 'kpi-card', typeVersion: 1, props: {} });
    expect(w.placement).toEqual({ lg: { x: 24 - kpi.defaultSize.grid.w, y: 3, w: kpi.defaultSize.grid.w, h: kpi.defaultSize.grid.h } });
  });

  it('sem posição, no fim; editando outro breakpoint, o lg vai para o fim e o atual fica onde soltou', () => {
    expect(newWidget(doc, kpi, { breakpoint: 'lg', columns: 24 }).placement.lg).toMatchObject({ x: 0, y: 12 });
    const xs = newWidget(doc, kpi, { breakpoint: 'xs', at: { x: 0, y: 1 }, columns: 24 });
    expect(xs.placement.lg).toMatchObject({ x: 0, y: 12 });
    expect(xs.placement.xs).toMatchObject({ x: 0, y: 1 });
  });

  it('tipos liberados pelo tenant', () => {
    expect(enabledTypes(['*'])('gauge')).toBe(true);
    expect(enabledTypes(undefined)('gauge')).toBe(true);
    const so = enabledTypes(['kpi-card', 'line']);
    expect([so('kpi-card'), so('line'), so('gauge')]).toEqual([true, true, false]);
  });
});
