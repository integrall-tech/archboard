import { describe, expect, it } from 'vitest';
import type { Dashboard } from '../modelo';
import type { WidgetDefinition } from '../contrato/widget';
import { closesCycle, newNodeConfig, nextNodeId, orphanNodes, portsOf, splitEnd, type BlueprintEdge, type BlueprintNode } from './grafo';

const base: Dashboard = {
  schemaVersion: 1, name: 'P', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: {} },
  variables: [{ key: 'filial', type: 'string' }],
  widgets: [
    { id: 'w1', type: 'ranking', typeVersion: 1, placement: {}, data: { dataset: 'vendas' } },
    { id: 'w2', type: 'texto', typeVersion: 1, placement: {} },
    { id: 'g1', type: 'group', typeVersion: 1, placement: {}, popupOnly: true },
  ],
};
const defs: Record<string, Partial<WidgetDefinition>> = {
  ranking: { actions: [], events: [{ name: 'select', label: 'x' }] },
  texto: { actions: [{ name: 'destacar', label: 'x' }], events: [] },
};
const registry = { get: (t: string) => defs[t] as WidgetDefinition | undefined };
const ctx = { minRefreshSeconds: 30, routes: [] as string[], slots: [] as string[] };
const no = (id: string, kind: BlueprintNode['kind'], extra: Partial<BlueprintNode> = {}): BlueprintNode => ({ id, kind, x: 0, y: 0, ...extra });
const liga = (from: string, to: string): BlueprintEdge => ({ from, to });

describe('portas', () => {
  it('nó widget: eventos da definição; ações mais recarregar só com dataset', () => {
    expect(portsOf(no('n1', 'widget', { ref: 'w1' }), base, registry)).toEqual({ inputs: ['recarregar'], outputs: ['select'] });
    expect(portsOf(no('n2', 'widget', { ref: 'w2' }), base, registry)).toEqual({ inputs: ['destacar'], outputs: [] });
    expect(portsOf(no('n3', 'widget', { ref: 'sumiu' }), base, registry)).toEqual({ inputs: [], outputs: [] });
  });
  it('tipos fixos', () => {
    expect(portsOf(no('n', 'condition'), base, registry)).toEqual({ inputs: ['in'], outputs: ['true', 'false'] });
    expect(portsOf(no('n', 'timer'), base, registry)).toEqual({ inputs: ['start', 'stop'], outputs: ['tick'] });
  });
  it('separa nó e porta', () => {
    expect(splitEnd('n1:select')).toEqual({ node: 'n1', port: 'select' });
    expect(splitEnd('n1')).toBeUndefined();
    expect(splitEnd('n1:a:b')).toBeUndefined();
  });
});

describe('ciclo só através de timer (spec blueprint, "Ciclo direto")', () => {
  const nos = [no('a', 'condition'), no('b', 'transform'), no('t', 'timer')];
  it('recusa ligar de volta à própria entrada e fechar ciclo por outro nó', () => {
    expect(closesCycle(nos, [], 'a', 'a')).toBe(true);
    expect(closesCycle(nos, [liga('a:true', 'b:in')], 'b', 'a')).toBe(true);
  });
  it('aceita o ciclo que passa pelo timer', () => {
    expect(closesCycle(nos, [liga('a:true', 't:start'), liga('t:tick', 'b:in')], 'b', 'a')).toBe(false);
    expect(closesCycle(nos, [liga('a:true', 'b:in')], 'b', 't')).toBe(false);
  });
});

describe('órfãos e ids', () => {
  it('nó que aponta para widget removido', () => {
    const doc: Dashboard = { ...base, blueprint: { nodes: [no('n1', 'widget', { ref: 'w1' }), no('n2', 'visibility', { targets: ['w2', 'x'] }),
      no('n3', 'popup', { target: { type: 'group', ref: 'g9' } }), no('n4', 'condition', { expr: 'valor' })], edges: [] } };
    expect(orphanNodes(doc)).toEqual(['n2', 'n3']);
    expect(nextNodeId(doc)).toBe('n5');
  });
});

describe('nó novo já válido', () => {
  it('usa a primeira variável, widget, grupo de popup e o piso do temporizador', () => {
    expect(newNodeConfig('variable', base, ctx)).toEqual({ config: { key: 'filial' } });
    expect(newNodeConfig('visibility', base, ctx)).toEqual({ config: { targets: ['w1'] } });
    expect(newNodeConfig('popup', base, ctx)).toEqual({ config: { target: { type: 'group', ref: 'g1' } } });
    expect(newNodeConfig('stream', base, ctx)).toEqual({ config: { ref: 'w1' } });
    expect(newNodeConfig('timer', base, ctx)).toEqual({ config: { intervalSeconds: 60 } });
    expect(newNodeConfig('timer', base, { ...ctx, minRefreshSeconds: 90 })).toEqual({ config: { intervalSeconds: 90 } });
  });
  it('sem como nascer válido, diz o que falta', () => {
    expect(newNodeConfig('navigate', base, ctx)).toEqual({ missing: 'blueprint.falta.rota' });
    expect(newNodeConfig('navigate', base, { ...ctx, routes: ['clientes'] })).toEqual({ config: { target: { type: 'route', route: 'clientes' } } });
    const vazio: Dashboard = { ...base, widgets: [], variables: [] };
    expect(newNodeConfig('variable', vazio, ctx)).toEqual({ missing: 'blueprint.falta.variavel' });
    expect(newNodeConfig('popup', vazio, ctx)).toEqual({ missing: 'blueprint.falta.popup' });
    expect(newNodeConfig('popup', vazio, { ...ctx, slots: ['detalhe'] })).toEqual({ config: { target: { type: 'dashboard', slot: 'detalhe' } } });
  });
});
