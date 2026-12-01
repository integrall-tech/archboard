// Tarefa 8.3: desfazer e refazer para cada comando do editor. Cada comando exportado por comandos.ts
// precisa estar aqui: o último teste falha quando um comando novo entra sem caso.
import { describe, expect, it } from 'vitest';
import type { Dashboard, DashboardWidget } from '../modelo';
import * as comandos from './comandos';
import type { Command } from './comandos';
import { createEditorStore } from './store';

const {
  addFilter, addVariable, addWidget, batch, insertWidgets, moveToParent, removeFilter, removeVariable, removeWidgets,
  renameDashboard, reorderWidget, resetBreakpoint, setFilterTarget, setInteraction, setLayout, setPlacement, setPlacements,
  setRefresh, setTheme, setWidgetProp, setWidgetStyle, updateVariable, updateWidget,
} = comandos;

const w = (id: string, extra: Partial<DashboardWidget> = {}): DashboardWidget => ({
  id, type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, ...extra,
});

const base: Dashboard = {
  schemaVersion: 1, name: 'Vendas', layout: { mode: 'grid', columns: 24, gap: 8 },
  theme: { scheme: 'light', palette: 'default' },
  refresh: { intervalSeconds: 300 },
  variables: [{ key: 'filial', type: 'string', default: 'mga' }, { key: 'periodo', type: 'dateRange' }],
  filters: [{ id: 'f1', variable: 'filial', targets: ['c'] }],
  widgets: [
    w('a', { data: { dataset: 'vendas.total' }, style: { background: '#fff' }, props: { title: 'A', axis: { min: 0 } } }),
    w('b', { interactions: [{ event: 'select', variable: 'filial' }] }),
    w('c', { data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } }),
    w('caixa', { type: 'container' }),
    w('filho', { parent: { id: 'caixa' } }),
  ],
} as Dashboard;

/** Um ou mais casos por comando; a chave é o nome exportado. */
const casos: Record<string, [string, Command][]> = {
  renameDashboard: [['renomear', renameDashboard('Outro')]],
  setTheme: [['esquema', setTheme({ scheme: 'dark' })], ['fundo novo', setTheme({ background: '#000' })]],
  addWidget: [['no fim', addWidget(w('novo'))], ['na posição', addWidget(w('novo'), 1)]],
  removeWidgets: [['um', removeWidgets(['b'])], ['três', removeWidgets(['a', 'b', 'c'])], ['estrutura com filho', removeWidgets(['caixa'])]],
  updateWidget: [['nome e props', updateWidget('a', { name: 'Faturamento', props: { title: 'X' } })], ['tirar dados', updateWidget('a', { data: undefined })]],
  setPlacement: [['mover', setPlacement('a', 'xs', { x: 0, y: 3, w: 24, h: 6 })]],
  setPlacements: [['vários', setPlacements('md', new Map([['a', { x: 1, y: 0, w: 6, h: 6 }], ['b', { x: 7, y: 0, w: 6, h: 6 }]]))]],
  batch: [['colar', batch('editor.comando.colar', [addWidget(w('x')), updateWidget('x', { hidden: true }), removeWidgets(['c'])])]],
  reorderWidget: [['para trás', reorderWidget('c', 0)], ['para frente', reorderWidget('a', 2)]],
  addVariable: [['nova', addVariable({ key: 'familia', type: 'string' })]],
  updateVariable: [['default', updateVariable('filial', { key: 'filial', type: 'string', default: 'ldb' })]],
  removeVariable: [['em uso', removeVariable('filial')], ['livre', removeVariable('periodo')]],
  resetBreakpoint: [['xs pelo lg', resetBreakpoint('xs', 'lg')]],
  insertWidgets: [['com filho', insertWidgets([w('n1'), w('n2', { parent: { id: 'caixa' } })])]],
  moveToParent: [['para dentro', moveToParent('b', { id: 'caixa' })], ['para fora', moveToParent('filho', undefined)]],
  setWidgetProp: [['raiz', setWidgetProp('a', 'title', 'Novo')], ['aninhada', setWidgetProp('a', 'axis.min', 10)], ['apagar', setWidgetProp('a', 'title', undefined)]],
  setWidgetStyle: [['novo', setWidgetStyle('b', 'radius', 12)], ['apagar', setWidgetStyle('a', 'background', undefined)]],
  setInteraction: [['ligar', setInteraction('a', 'select', 'periodo')], ['desligar', setInteraction('b', 'select', undefined)]],
  setLayout: [['espaçamento', setLayout({ gap: 12 })], ['tirar colunas', setLayout({ columns: undefined })]],
  setRefresh: [['mudar', setRefresh(120)], ['desligar', setRefresh(undefined)]],
  addFilter: [['novo', addFilter({ id: 'f2', variable: 'periodo', targets: [] })]],
  removeFilter: [['excluir', removeFilter('f1')]],
  setFilterTarget: [['marcar', setFilterTarget('f1', 'a', true, 'filial')], ['desmarcar', setFilterTarget('f1', 'c', false)]],
};

/** Exportações de comandos.ts que não são comandos (funções de apoio). */
const APOIO = new Set(['withDescendants', 'effectiveCell']);

describe('desfazer e refazer para cada comando (tarefa 8.3)', () => {
  const todos = Object.entries(casos).flatMap(([nome, lista]) => lista.map(([caso, cmd]) => [`${nome}: ${caso}`, cmd] as const));

  it.each(todos)('%s', (_nome, cmd) => {
    // Direto no comando: aplicar muda, reverter volta, reaplicar repete.
    const depois = cmd.apply(base);
    expect(depois).not.toEqual(base);
    expect(cmd.revert(depois)).toEqual(base);
    expect(cmd.apply(base)).toEqual(depois);

    // Pelo store, como o editor usa: desfazer, refazer e desfazer de novo.
    const store = createEditorStore(structuredClone(base));
    store.execute(cmd);
    const aplicado = store.getState().doc;
    expect(aplicado).toEqual(depois);
    expect(store.undo()).toBe(true);
    expect(store.getState().doc).toEqual(base);
    expect(store.redo()).toBe(true);
    expect(store.getState().doc).toEqual(aplicado);
    expect(store.undo()).toBe(true);
    expect(store.getState().doc).toEqual(base);
    expect(store.getState().canUndo).toBe(false);
  });

  it('todo comando exportado tem caso', () => {
    const exportados = Object.entries(comandos).filter(([n, v]) => typeof v === 'function' && !APOIO.has(n)).map(([n]) => n).sort();
    expect(Object.keys(casos).sort()).toEqual(exportados);
  });

  // Cenário: Desfazer exclusão.
  it('excluir três e desfazer devolve posição, dados e estilo originais', () => {
    const store = createEditorStore(base);
    store.select(['a', 'b', 'c']);
    store.execute(removeWidgets(['a', 'b', 'c']));
    expect(store.getState().doc.widgets.map((x) => x.id)).toEqual(['caixa', 'filho']);
    store.undo();
    expect(store.getState().doc.widgets).toEqual(base.widgets);
  });
});
