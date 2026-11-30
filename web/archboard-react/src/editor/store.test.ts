import { describe, expect, it, vi } from 'vitest';
import type { Dashboard, DashboardWidget } from '../modelo';
import { createEditorStore, MIN_UNDO_STEPS } from './store';
import { addFilter, addWidget, batch, effectiveCell, insertWidgets, moveToParent, removeFilter, removeWidgets, setFilterTarget, renameDashboard, resetBreakpoint, setPlacement, setPlacements, setTheme, updateWidget, type Command } from './comandos';

const w = (id: string, extra: Partial<DashboardWidget> = {}): DashboardWidget => ({
  id, type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, ...extra,
});
const painel = (widgets: DashboardWidget[]): Dashboard => ({
  schemaVersion: 1, name: 'Vendas', layout: { mode: 'grid' }, widgets,
});

describe('comandos: aplicar e reverter devolvem o documento original', () => {
  const base: Dashboard = { ...painel([
    w('a', { data: { dataset: 'vendas.total' }, style: { background: '#fff' } }), w('b'),
    w('c', { data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } }),
    w('caixa', { type: 'container' }), w('filho', { parent: { id: 'caixa' } }),
  ]), filters: [{ id: 'f1', variable: 'filial', targets: ['c'] }] };
  const casos: [string, Command][] = [
    ['renomear', renameDashboard('Outro')],
    ['tema', setTheme({ scheme: 'dark' })],
    ['adicionar', addWidget(w('novo'), 1)],
    ['excluir', removeWidgets(['b'])],
    ['excluir estrutura', removeWidgets(['caixa'])],
    ['alterar', updateWidget('a', { name: 'Faturamento', props: { title: 'X' } })],
    ['mover', setPlacement('a', 'xs', { x: 0, y: 3, w: 24, h: 6 })],
    ['mover vários', setPlacements('md', new Map([['a', { x: 1, y: 0, w: 6, h: 6 }], ['b', { x: 7, y: 0, w: 6, h: 6 }]]))],
    ['redefinir', resetBreakpoint('xs', 'lg')],
    ['inserir', insertWidgets([w('n1'), w('n2', { parent: { id: 'caixa' } })])],
    ['para dentro', moveToParent('b', { id: 'caixa' })],
    ['para fora', moveToParent('filho', undefined)],
    ['novo filtro', addFilter({ id: 'f2', variable: 'periodo', targets: [] })],
    ['excluir filtro', removeFilter('f1')],
    ['marcar alvo', setFilterTarget('f1', 'a', true, 'filial')],
    ['desmarcar alvo', setFilterTarget('f1', 'c', false)],
    ['lote', batch('editor.comando.colar', [addWidget(w('x')), updateWidget('x', { hidden: true }), removeWidgets(['c'])])],
  ];
  it.each(casos)('%s', (_nome, cmd) => {
    const depois = cmd.apply(base);
    expect(depois).not.toEqual(base);
    expect(cmd.revert(depois)).toEqual(base);
    // Reaplicar (refazer) dá o mesmo resultado.
    expect(cmd.apply(base)).toEqual(depois);
  });

  it('marcar alvo liga o parâmetro à variável; desmarcar tira a ligação', () => {
    const marcado = setFilterTarget('f1', 'a', true, 'filial').apply(base);
    expect(marcado.filters![0]!.targets).toEqual(['c', 'a']);
    expect(marcado.widgets[0]!.data!.params).toEqual({ filial: '{{filial}}' });
    const desmarcado = setFilterTarget('f1', 'c', false).apply(base);
    expect(desmarcado.filters![0]!.targets).toEqual([]);
    expect(desmarcado.widgets[2]!.data!.params).toEqual({});
  });

  // Cenário: Excluir a estrutura (spec designer).
  it('excluir uma estrutura exclui os filhos, e reverter devolve os três na mesma ordem', () => {
    const cmd = removeWidgets(['caixa']);
    const depois = cmd.apply(base);
    expect(depois.widgets.map((x) => x.id)).toEqual(['a', 'b', 'c']);
    expect(cmd.revert(depois).widgets.map((x) => x.id)).toEqual(['a', 'b', 'c', 'caixa', 'filho']);
  });

  it('mover num breakpoint não muda os outros', () => {
    const depois = setPlacement('a', 'xs', { x: 0, y: 3, w: 24, h: 6 }).apply(base);
    expect(depois.widgets[0]!.placement).toEqual({ lg: { x: 0, y: 0, w: 6, h: 6 }, xs: { x: 0, y: 3, w: 24, h: 6 } });
  });
});

describe('posições por breakpoint', () => {
  const w1 = w('a', { placement: { lg: { x: 0, y: 0, w: 6, h: 6 }, xs: { x: 0, y: 6, w: 24, h: 4 } } });
  const w2 = w('b', { placement: { lg: { x: 6, y: 0, w: 6, h: 6 } } });

  it('posição efetiva: a própria ou a do maior mais próximo', () => {
    expect(effectiveCell(w1, 'xs')).toEqual({ x: 0, y: 6, w: 24, h: 4 });
    expect(effectiveCell(w2, 'xs')).toEqual({ x: 6, y: 0, w: 6, h: 6 });
    expect(effectiveCell(w2, 'md')).toEqual({ x: 6, y: 0, w: 6, h: 6 });
  });

  it('redefinir xs a partir do lg copia as posições, e reverter devolve a própria ou nenhuma', () => {
    const doc = painel([w1, w2]);
    const cmd = resetBreakpoint('xs', 'lg');
    const depois = cmd.apply(doc);
    expect(depois.widgets.map((x) => x.placement.xs)).toEqual([{ x: 0, y: 0, w: 6, h: 6 }, { x: 6, y: 0, w: 6, h: 6 }]);
    const volta = cmd.revert(depois);
    expect(volta.widgets[0]!.placement.xs).toEqual({ x: 0, y: 6, w: 24, h: 4 });
    expect('xs' in volta.widgets[1]!.placement).toBe(false);
  });

  // Cenário: Ajuste só no celular.
  it('mover com xs ativo não muda os outros breakpoints', () => {
    const depois = setPlacements('xs', new Map([['b', { x: 0, y: 12, w: 24, h: 6 }]])).apply(painel([w1, w2]));
    expect(depois.widgets[1]!.placement).toEqual({ lg: { x: 6, y: 0, w: 6, h: 6 }, xs: { x: 0, y: 12, w: 24, h: 6 } });
  });
});

describe('store do editor', () => {
  // Cenário: Desfazer exclusão.
  it('excluir três selecionados e desfazer devolve os três com posição, dados e estilo', () => {
    const original = painel([
      w('a', { data: { dataset: 'vendas.total', mapping: { value: 'total' } } }),
      w('b', { placement: { lg: { x: 6, y: 0, w: 6, h: 6 }, xs: { x: 0, y: 6, w: 24, h: 6 } } }),
      w('c', { style: { background: '#fff3bf', radius: 4 } }), w('d'),
    ]);
    const store = createEditorStore(original);
    store.select(['a', 'b', 'c']);
    store.execute(removeWidgets(store.getState().selection));
    expect(store.getState().doc.widgets.map((x) => x.id)).toEqual(['d']);
    expect(store.getState().selection).toEqual([]);

    expect(store.undo()).toBe(true);
    expect(store.getState().doc).toEqual(original);
    expect(store.getState().canRedo).toBe(true);
  });

  it('refazer; comando novo limpa o refazer; versão conta cada alteração', () => {
    const store = createEditorStore(painel([w('a')]));
    store.execute(renameDashboard('Um'));
    store.execute(renameDashboard('Dois'));
    store.undo();
    expect(store.getState().doc.name).toBe('Um');
    store.redo();
    expect(store.getState().doc.name).toBe('Dois');
    store.undo();
    store.execute(renameDashboard('Três'));
    expect(store.getState().canRedo).toBe(false);
    expect(store.redo()).toBe(false);
    expect(store.getState().version).toBe(6);
  });

  it('guarda no mínimo 100 passos, ou o parâmetro do tenant se for maior', () => {
    const store = createEditorStore(painel([]), { undoSteps: 10 });
    for (let i = 0; i < 130; i++) store.execute(renameDashboard(`n${i}`));
    let n = 0;
    while (store.undo()) n++;
    expect(n).toBe(MIN_UNDO_STEPS);
    expect(store.getState().doc.name).toBe('n29');

    const maior = createEditorStore(painel([]), { undoSteps: 150 });
    for (let i = 0; i < 200; i++) maior.execute(renameDashboard(`n${i}`));
    let m = 0;
    while (maior.undo()) m++;
    expect(m).toBe(150);
  });

  it('avisa os assinantes; reset recomeça o histórico e conta como salvo', () => {
    const store = createEditorStore(painel([w('a')]));
    const ouvinte = vi.fn();
    const sair = store.subscribe(ouvinte);
    store.execute(renameDashboard('X'));
    expect(ouvinte).toHaveBeenCalledTimes(1);
    store.reset(painel([w('b')]));
    expect(store.getState().canUndo).toBe(false);
    expect(store.getState().version).toBe(store.getState().savedVersion);
    sair();
    store.execute(renameDashboard('Y'));
    expect(ouvinte).toHaveBeenCalledTimes(2);
  });

  it('seleção ignora ids que não existem', () => {
    const store = createEditorStore(painel([w('a')]));
    store.select(['a', 'fantasma']);
    expect(store.getState().selection).toEqual(['a']);
  });
});
