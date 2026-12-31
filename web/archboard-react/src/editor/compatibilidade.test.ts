import { describe, expect, it } from 'vitest';
import type { DatasetInfo } from '../api/tipos';
import { builtinWidgets } from '../registro/catalogo';
import { autoMapping, autoParams, isCompatible, switchDataset } from './compatibilidade';

const ds = (key: string, output: DatasetInfo['output'], params: DatasetInfo['params'] = []): DatasetInfo => ({ key, name: key, type: 'sql', params, output });
const porDia = ds('vendas.por-dia', [{ field: 'dia', role: 'time' }, { field: 'valor', role: 'measure', unit: 'BRL' }], [{ name: 'periodo', type: 'dateRange', required: true }]);
const total = ds('vendas.total', [{ field: 'total', role: 'measure' }, { field: 'pedidos', role: 'measure' }]);
const familias = ds('vendas.por-familia', [{ field: 'familia', role: 'dimension' }, { field: 'valor', role: 'measure' }]);
const contrato = (type: string) => builtinWidgets.find((d) => d.type === type)!.dataContract;

describe('datasets compatíveis', () => {
  // Cenário: Gráfico de linha.
  it('linha pede tempo ou dimensão e medida', () => {
    expect([porDia, total, familias].filter((d) => isCompatible(contrato('line'), d)).map((d) => d.key)).toEqual(['vendas.por-dia', 'vendas.por-familia']);
  });

  it('cartão de KPI só pede medida; tabela aceita tudo', () => {
    expect(isCompatible(contrato('kpi-card'), total)).toBe(true);
    expect([porDia, total, familias].every((d) => isCompatible(contrato('data-table'), d))).toBe(true);
  });

  it('ligação inicial: primeiro campo compatível de cada papel, sem repetir', () => {
    expect(autoMapping(contrato('line'), porDia)).toEqual({ category: 'dia', value: 'valor' });
    expect(autoMapping(contrato('kpi-card'), total)).toEqual({ value: 'total', compare: 'pedidos' });
  });

  it('parâmetros com variável de mesmo nome recebem {{nome}}', () => {
    expect(autoParams(porDia, [{ key: 'periodo', type: 'dateRange' }, { key: 'filial', type: 'string' }])).toEqual({ periodo: '{{periodo}}' });
    expect(autoParams(porDia, undefined)).toEqual({});
  });

  // Cenários (spec designer, "Troca de dataset").
  describe('troca de dataset', () => {
    const p = (type: 'date' | 'string', options?: string[]) => ({ name: type === 'date' ? 'de' : 'dimensoes', type, required: true, options: options?.map((value) => ({ value })) });
    const saida = [{ field: 'mes', role: 'time' as const }, { field: 'vendedor', role: 'dimension' as const }, { field: 'valor', role: 'measure' as const }];
    const faturamento = ds('faturamento', saida, [p('date'), p('string')]);
    const data = { dataset: 'faturamento', params: { de: '{{ano.inicio}}', dimensoes: 'mes' }, mapping: { category: 'mes', value: 'valor' } };

    it('mantém o parâmetro de mesmo nome e tipo, e a série vazia continua vazia', () => {
      expect(switchDataset(contrato('line'), { data, dataset: faturamento }, ds('clientes', saida, [p('date'), p('string')]), undefined))
        .toEqual({ ...data, dataset: 'clientes' });
    });

    it('descarta o que o novo dataset não aceita: parâmetro ausente, de outro tipo ou fora das opções', () => {
      const outro = ds('outro', saida, [{ ...p('date'), type: 'number' }, p('string', ['vendedor'])]);
      expect(switchDataset(contrato('line'), { data, dataset: faturamento }, outro, undefined).params).toEqual({});
    });

    it('campo que não existe no novo dataset é trocado pelo primeiro compatível', () => {
      expect(switchDataset(contrato('line'), { data, dataset: faturamento }, familias, undefined).mapping).toEqual({ category: 'familia', value: 'valor' });
    });
  });
});
