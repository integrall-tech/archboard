import { describe, expect, it } from 'vitest';
import type { DatasetInfo } from '../api/tipos';
import { builtinWidgets } from '../registro/catalogo';
import type { Dashboard } from '../modelo';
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
