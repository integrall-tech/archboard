import { describe, expect, it } from 'vitest';
import type { Dashboard } from '../../modelo';
import { createEditorStore } from '../store';
import { addNode, connect, moveNodes, removeElements, updateNode } from './comandos';

const doc: Dashboard = { schemaVersion: 1, name: 'P', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: {} }, widgets: [] };

describe('comandos do blueprint', () => {
  it('acrescenta, liga, move, altera e exclui, tudo desfazível', () => {
    const store = createEditorStore(doc);
    store.execute(addNode({ id: 'n1', kind: 'condition', expr: 'valor', x: 0, y: 0 }));
    store.execute(addNode({ id: 'n2', kind: 'transform', expr: 'valor', x: 300, y: 0 }));
    store.execute(connect('n1:true', 'n2:in'));
    store.execute(connect('n1:true', 'n2:in'));
    expect(store.getState().doc.blueprint?.edges).toEqual([{ from: 'n1:true', to: 'n2:in' }]);
    store.execute(moveNodes(new Map([['n2', { x: 320.4, y: 40.6 }]])));
    expect(store.getState().doc.blueprint?.nodes?.[1]).toMatchObject({ x: 320, y: 41 });
    store.execute(updateNode('n1', { expr: 'valor.total > 1', key: undefined }));
    expect(store.getState().doc.blueprint?.nodes?.[0]).toEqual({ id: 'n1', kind: 'condition', expr: 'valor.total > 1', x: 0, y: 0 });
    // Excluir o nó leva as ligações dele.
    store.execute(removeElements(['n1'], []));
    expect(store.getState().doc.blueprint).toEqual({ nodes: [{ id: 'n2', kind: 'transform', expr: 'valor', x: 320, y: 41 }], edges: [] });
    store.undo();
    expect(store.getState().doc.blueprint?.edges).toHaveLength(1);
    while (store.undo()) { /* até o começo */ }
    expect(store.getState().doc).toEqual(doc);
  });

  it('exclui ligação pela posição', () => {
    const store = createEditorStore(doc);
    store.execute(addNode({ id: 'a', kind: 'condition', expr: 'valor', x: 0, y: 0 }));
    store.execute(addNode({ id: 'b', kind: 'transform', expr: 'valor', x: 0, y: 0 }));
    store.execute(connect('a:true', 'b:in'));
    store.execute(connect('a:false', 'b:in'));
    store.execute(removeElements([], [0]));
    expect(store.getState().doc.blueprint?.edges).toEqual([{ from: 'a:false', to: 'b:in' }]);
  });
});
