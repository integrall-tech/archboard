import { describe, expect, it } from 'vitest';
import type { DatasetInfo } from '../api/tipos';
import { builtinWidgets } from '../registro/catalogo';
import type { Dashboard } from '../modelo';
import type { WidgetDefinition } from '../contrato/widget';
import { problemsFromViolations, validateForPublish } from './validacao';

const registry = { get: (type: string) => builtinWidgets.find((d) => d.type === type) };
const datasets: DatasetInfo[] = [
  { key: 'vendas.total', name: 'Totais', type: 'sql', params: [{ name: 'periodo', type: 'dateRange', required: true }], output: [{ field: 'total', role: 'measure' }] },
];
const painel = (widgets: Dashboard['widgets'], extra: Partial<Dashboard> = {}): Dashboard =>
  ({ schemaVersion: 1, name: 'p', layout: { mode: 'grid' }, variables: [{ key: 'periodo', type: 'dateRange' }], widgets, ...extra }) as Dashboard;
const w = (id: string, type: string, rest: object = {}) => ({ id, type, typeVersion: 1, placement: {}, ...rest }) as Dashboard['widgets'][number];

describe('validação antes de publicar', () => {
  it('painel válido não tem problemas', () => {
    const doc = painel([
      w('k', 'kpi-card', { data: { dataset: 'vendas.total', params: { periodo: '{{periodo}}' }, mapping: { value: 'total' } } }),
      w('t', 'rich-text'),
      w('c', 'date-range', { props: { variable: 'periodo' } }),
    ]);
    expect(validateForPublish(doc, registry, datasets)).toEqual([]);
  });

  it('aponta dataset, campo, parâmetro, variável e controle, cada um no widget', () => {
    const doc = painel([
      w('a', 'line'),
      w('b', 'kpi-card', { data: { dataset: 'vendas.total', params: { x: '{{nada}}' } } }),
      w('c', 'kpi-card', { data: { dataset: 'sumiu', mapping: { value: 'v' } } }),
      w('d', 'select'),
      w('e', 'bar', { interactions: [{ event: 'select', variable: 'familia' }] }),
    ], { filters: [{ id: 'f1', variable: 'outra', targets: [] }] });
    expect(validateForPublish(doc, registry, datasets).map((p) => [p.widgetId, p.key, p.params])).toEqual([
      ['a', 'validacao.sem-dataset', undefined],
      ['b', 'validacao.sem-campo', { role: 'value' }],
      ['b', 'validacao.sem-parametro', { param: 'periodo' }],
      ['b', 'validacao.variavel-desconhecida', { variable: 'nada' }],
      ['c', 'validacao.dataset-desconhecido', { dataset: 'sumiu' }],
      ['d', 'validacao.controle-sem-variavel', undefined],
      ['e', 'validacao.sem-dataset', undefined],
      ['e', 'validacao.variavel-desconhecida', { variable: 'familia' }],
      [undefined, 'validacao.filtro-sem-variavel', { variable: 'outra' }],
    ]);
  });

  it('botão sem variável que aciona o blueprint publica; sem ligação, continua sem variável', () => {
    const doc = painel([
      w('navega', 'button', { props: { label: 'Abrir a Gestão de docas' } }),
      w('solto', 'button', { props: { label: 'Não faz nada' } }),
    ], { blueprint: {
      nodes: [
        { id: 'b1', kind: 'widget', ref: 'navega', x: 0, y: 0 },
        { id: 'n1', kind: 'navigate', target: { type: 'route', route: 'cargo.gestao-docas' }, x: 200, y: 0 },
        { id: 'b2', kind: 'widget', ref: 'solto', x: 0, y: 120 },
      ],
      edges: [{ from: 'b1:click', to: 'n1:go' }],
    } } as unknown as Partial<Dashboard>);
    expect(validateForPublish(doc, registry, datasets).map((p) => [p.widgetId, p.key])).toEqual([
      ['solto', 'validacao.controle-sem-variavel'],
    ]);
  });

  it('aceita início e fim de um período; outro caminho é variável que não existe', () => {
    const doc = painel([
      w('a', 'kpi-card', { data: { dataset: 'vendas.total', mapping: { value: 'total' },
        params: { periodo: '{{periodo}}', de: '{{periodo.inicio}}', ate: '{{ periodo.fim }}' } } }),
      w('b', 'kpi-card', { data: { dataset: 'vendas.total', mapping: { value: 'total' },
        params: { periodo: '{{periodo}}', x: '{{periodo.meio}}', y: '{{filial.codigo}}', z: '{{nada.inicio}}' } } }),
    ], { variables: [{ key: 'periodo', type: 'dateRange' }, { key: 'filial', type: 'string' }] } as Partial<Dashboard>);
    expect(validateForPublish(doc, registry, datasets).map((p) => [p.widgetId, p.key, p.params])).toEqual([
      ['b', 'validacao.variavel-desconhecida', { variable: 'periodo.meio' }],
      ['b', 'validacao.variavel-desconhecida', { variable: 'filial.codigo' }],
      ['b', 'validacao.variavel-desconhecida', { variable: 'nada.inicio' }],
    ]);
  });

  it('sem o catálogo carregado, não acusa dataset desconhecido', () => {
    const doc = painel([w('c', 'kpi-card', { data: { dataset: 'sumiu', mapping: { value: 'v' } } })]);
    expect(validateForPublish(doc, registry, undefined)).toEqual([]);
  });

  it('violações do núcleo: o caminho aponta o widget', () => {
    const doc = painel([w('a', 'kpi-card'), w('b', 'kpi-card')]);
    expect(problemsFromViolations(doc, [{ path: '$.widgets[1].data', code: 'x.y', dataset: 'd' }, { path: '$.refresh', code: 'minimum' }])).toEqual([
      { key: 'validacao.servidor', params: { code: 'x.y', path: '$.widgets[1].data', dataset: 'd' }, widgetId: 'b' },
      { key: 'validacao.servidor', params: { code: 'minimum', path: '$.refresh' }, widgetId: undefined },
    ]);
    expect(problemsFromViolations(doc, undefined)).toEqual([]);
  });
});

describe('blueprint na publicação (RFC-004, seção 1.3)', () => {
  const registro = { get: (t: string) => (t === 'ranking' ? { actions: [], events: [{ name: 'select', label: 'x' }], dataContract: undefined, category: 'table' } as unknown as WidgetDefinition : undefined) };
  const doc = (edges: { from: string; to: string }[], ref = 'w1'): Dashboard => ({
    schemaVersion: 1, name: 'P', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: {} },
    widgets: [{ id: 'w1', type: 'ranking', typeVersion: 1, placement: {} }],
    blueprint: { nodes: [{ id: 'n1', kind: 'widget', ref, x: 0, y: 0 }, { id: 'n2', kind: 'condition', expr: 'valor', x: 0, y: 0 }], edges },
  });
  it('porta que o widget declara passa; porta desconhecida e nó órfão bloqueiam', () => {
    expect(validateForPublish(doc([{ from: 'n1:select', to: 'n2:in' }]), registro, undefined)).toEqual([]);
    expect(validateForPublish(doc([{ from: 'n1:clicar', to: 'n2:in' }]), registro, undefined))
      .toEqual([{ key: 'validacao.blueprint.porta', params: { node: 'n1', port: 'clicar' } }]);
    expect(validateForPublish(doc([], 'w9'), registro, undefined)).toEqual([{ key: 'validacao.blueprint.orfao', params: { node: 'n1' } }]);
  });
});
