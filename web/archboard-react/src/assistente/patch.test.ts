// Patch do assistente no designer (add-design-assistant, 4.2 e 4.3).
import { describe, expect, it } from 'vitest';
import type { AssistantPatch } from '../api/tipos';
import type { Dashboard } from '../modelo';
import { createEditorStore } from '../editor/store';
import { applyPatch, draftLayer, finalizePatch, patchCommand } from './patch';

const painel = (): Dashboard => ({
  schemaVersion: 1, name: 'Vendas', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8 },
  filters: [{ id: 'f1', variable: 'filial', targets: ['w1', 'abas'] }],
  widgets: [
    { id: 'w1', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, props: { title: 'Faturamento' } },
    { id: 'gauge-1', type: 'gauge', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } } },
    { id: 'abas', type: 'tabs', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 12, h: 10 } } },
    { id: 'a1', type: 'kpi-card', typeVersion: 1, parent: { id: 'abas', slot: 't1' }, placement: { lg: { x: 0, y: 0, w: 6, h: 4 } } },
  ],
} as unknown as Dashboard);

const tres: AssistantPatch = {
  summary: 'Três widgets',
  ops: [
    { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, placement: { lg: { x: 0, y: 10, w: 6, h: 6 } } } },
    { op: 'addWidget', widget: { id: 'novo-2', type: 'gauge', typeVersion: 1, placement: { lg: { x: 6, y: 10, w: 6, h: 6 } } } },
    { op: 'addWidget', widget: { id: 'novo-3', type: 'line', typeVersion: 1, placement: { lg: { x: 12, y: 10, w: 6, h: 6 } } } },
    { op: 'addFilter', filter: { id: 'f2', variable: 'filial', targets: ['novo-3', 'w1'] } },
    { op: 'moveWidget', id: 'novo-2', placement: { lg: { x: 18, y: 10, w: 6, h: 6 } } },
  ],
};

describe('patch do assistente', () => {
  it('aplica sem mutar e marca o que é novo, alterado e removido', () => {
    const antes = painel();
    const r = applyPatch(antes, {
      summary: 's',
      ops: [
        { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, placement: {} } },
        { op: 'updateWidget', id: 'w1', set: { 'props.title': null, 'data.params.filial': '{{filial}}' } },
        { op: 'updateWidget', id: 'novo-1', set: { 'props.title': 'Meta' } },
        { op: 'removeWidget', id: 'abas' },
        { op: 'setTheme', theme: { scheme: 'dark' } },
      ],
    });
    expect([...r.added]).toEqual(['novo-1']);
    expect([...r.changed]).toEqual(['w1']);
    expect([...r.removed].sort()).toEqual(['a1', 'abas']);
    const w1 = r.doc.widgets!.find((w) => w.id === 'w1')!;
    expect(w1.props?.title).toBeUndefined();
    expect(w1.data?.params).toEqual({ filial: '{{filial}}' });
    expect(r.doc.filters![0]!.targets).toEqual(['w1']);
    expect(r.doc.theme).toEqual({ scheme: 'dark' });
    expect(antes).toEqual(painel());
  });

  it('troca os ids provisórios pelos definitivos, com as referências do patch', () => {
    const { patch, ids } = finalizePatch(painel(), tres);
    // "gauge-1" já existe: os medidores novos viram gauge-2 e gauge-3.
    expect(Object.fromEntries(ids)).toEqual({ 'novo-1': 'gauge-2', 'novo-2': 'gauge-3', 'novo-3': 'line-1' });
    const r = applyPatch(painel(), patch);
    expect(r.doc.widgets!.map((w) => w.id)).toEqual(['w1', 'gauge-1', 'abas', 'a1', 'gauge-2', 'gauge-3', 'line-1']);
    expect(r.doc.filters![1]!.targets).toEqual(['line-1', 'w1']);
    expect(r.doc.widgets!.find((w) => w.id === 'gauge-3')!.placement).toEqual({ lg: { x: 18, y: 10, w: 6, h: 6 } });
    expect(JSON.stringify(r.doc)).not.toContain('novo-');
  });

  // Cenário: Aceitar o rascunho — os três widgets entram e um único desfazer remove os três.
  it('aceitar é um passo só de desfazer', () => {
    const store = createEditorStore(painel());
    store.execute(patchCommand(finalizePatch(painel(), tres).patch));
    expect(store.getState().doc.widgets).toHaveLength(7);
    store.undo();
    expect(store.getState().doc).toEqual(painel());
    expect(store.getState().canUndo).toBe(false);
    store.redo();
    expect(store.getState().doc.widgets).toHaveLength(7);
  });

  it('camada de rascunho: removidos aparecem, tudo travado, com as marcas', () => {
    const { doc, marks } = draftLayer(painel(), { summary: 's', ops: [
      { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, placement: {} } },
      { op: 'removeWidget', id: 'gauge-1' },
      { op: 'updateWidget', id: 'w1', set: { 'props.title': 'Receita' } },
    ] });
    expect(Object.fromEntries(marks)).toEqual({ 'novo-1': 'added', w1: 'changed', 'gauge-1': 'removed' });
    expect(doc.widgets!.map((w) => w.id).sort()).toEqual(['a1', 'abas', 'gauge-1', 'novo-1', 'w1']);
    expect(doc.widgets!.every((w) => w.locked)).toBe(true);
  });
});
