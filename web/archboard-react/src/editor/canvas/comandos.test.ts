import { describe, expect, it } from 'vitest';
import type { Dashboard, DashboardWidget } from '../../modelo';
import { createEditorStore } from '../store';
import type { Command } from '../comandos';
import { agruparWidgets, caixaDe, desagruparWidget, newCanvasWidget, reordenarCamadas, setCanvasPlacements } from './comandos';
import { builtinWidgets } from '../../registro/catalogo';

const w = (id: string, x: number, y: number, extra: Partial<DashboardWidget> = {}): DashboardWidget =>
  ({ id, type: 'kpi-card', typeVersion: 1, placement: { x, y, w: 200, h: 100, rotation: 0, z: 1 }, ...extra }) as unknown as DashboardWidget;

const base: Dashboard = {
  schemaVersion: 1, name: 'Telão', layout: { mode: 'canvas', width: 1920, height: 1080, fit: 'contain' },
  widgets: [w('a', 100, 100), w('b', 400, 120, { placement: { x: 400, y: 120, w: 200, h: 100, rotation: 0, z: 2 } } as Partial<DashboardWidget>), w('c', 800, 400)],
} as Dashboard;

const casos: [string, Command][] = [
  ['mover', setCanvasPlacements(new Map([['a', { x: 110, y: 90, w: 200, h: 100, rotation: 0, z: 1 }]]))],
  ['girar dois', setCanvasPlacements(new Map([['a', { ...caixaDe(base.widgets[0]!), rotation: 15 }], ['b', { ...caixaDe(base.widgets[1]!), rotation: -30 }]]))],
  ['agrupar', agruparWidgets(['a', 'b'], 'group-1')],
  ['para o topo', reordenarCamadas(['a'], 'topo')],
];

describe('comandos do canvas: um passo de desfazer cada', () => {
  it.each(casos)('%s', (_n, cmd) => {
    const store = createEditorStore(structuredClone(base));
    store.execute(cmd);
    const depois = store.getState().doc;
    expect(depois).not.toEqual(base);
    store.undo();
    expect(store.getState().doc).toEqual(base);
    store.redo();
    expect(store.getState().doc).toEqual(depois);
  });

  // Cenário: Agrupar e desagrupar.
  it('agrupar e desagrupar devolvem a posição absoluta', () => {
    const store = createEditorStore(structuredClone(base));
    store.execute(agruparWidgets(['a', 'b'], 'group-1'));
    const doc = store.getState().doc;
    const g = doc.widgets.find((x) => x.id === 'group-1')!;
    expect(g.type).toBe('group');
    expect(caixaDe(g)).toMatchObject({ x: 100, y: 100, w: 500, h: 120, z: 2 });
    expect(doc.widgets.find((x) => x.id === 'b')).toMatchObject({ parent: { id: 'group-1' } });
    expect(caixaDe(doc.widgets.find((x) => x.id === 'b')!)).toMatchObject({ x: 300, y: 20 });
    store.execute(desagruparWidget('group-1'));
    const final = store.getState().doc;
    expect(final.widgets.map((x) => x.id).sort()).toEqual(['a', 'b', 'c']);
    expect(caixaDe(final.widgets.find((x) => x.id === 'b')!)).toMatchObject({ x: 400, y: 120 });
    expect(final.widgets.find((x) => x.id === 'b')!.parent).toBeUndefined();
  });

  it('novo widget no canvas: tamanho de canvas da definição, no ponto, acima dos outros', () => {
    const def = builtinWidgets.find((d) => d.type === 'donut')!;
    const n = newCanvasWidget(base, def, 'donut-1', { x: 300, y: 200 });
    expect(caixaDe(n)).toMatchObject({ x: 300, y: 200, w: def.defaultSize.canvas.w, h: def.defaultSize.canvas.h, z: 3 });
    // Sem ponto, no centro da tela; nunca fora dela.
    const centro = newCanvasWidget(base, def, 'donut-2');
    expect(centro.placement).toMatchObject({ x: (1920 - def.defaultSize.canvas.w) / 2 });
    expect(caixaDe(newCanvasWidget(base, def, 'd3', { x: 5000, y: -50 }))).toMatchObject({ x: 1920 - def.defaultSize.canvas.w, y: 0 });
  });
});
