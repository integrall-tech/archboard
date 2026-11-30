import { describe, expect, it } from 'vitest';
import { initialValues, interpolate, resolveParams } from './variaveis';

describe('variáveis e {{chave}} (tarefa 3.2)', () => {
  const values = { periodo: { inicio: '2026-11-01', fim: '2026-11-30' }, filial: 'mga', meta: 1480000, ativo: false, lojas: ['a', 'b'] };

  it('valor inteiro "{{chave}}" vira o valor com o tipo dele', () => {
    expect(resolveParams({ periodo: '{{periodo}}', meta: '{{ meta }}', ativo: '{{ativo}}', lojas: '{{lojas}}' }, values))
      .toEqual({ periodo: values.periodo, meta: 1480000, ativo: false, lojas: ['a', 'b'] });
  });

  it('sem valor, o parâmetro sai da chamada; caminho com ponto lê dentro do objeto', () => {
    expect(resolveParams({ filial: '{{filial}}', regiao: '{{regiao}}', inicio: '{{periodo.inicio}}' }, values))
      .toEqual({ filial: 'mga', inicio: '2026-11-01' });
  });

  it('{{chave}} no meio do texto é substituído; sem valor, por nada', () => {
    expect(interpolate('Vendas de {{filial}} {{regiao}}até hoje', values)).toBe('Vendas de mga até hoje');
    expect(resolveParams({ titulo: 'Filial {{filial}}', fixo: 10, lista: ['{{filial}}', '{{nada}}'] }, values))
      .toEqual({ titulo: 'Filial mga', fixo: 10, lista: ['mga'] });
  });

  it('padrões do painel, com os valores do hospedeiro por cima', () => {
    expect(initialValues([{ key: 'filial', type: 'string', default: 'todas' }, { key: 'x', type: 'number' }], { filial: 'ldb', extra: 1 }))
      .toEqual({ filial: 'ldb', extra: 1 });
    expect(initialValues([{ key: 'filial', type: 'string', default: 'todas' }], undefined)).toEqual({ filial: 'todas' });
  });
});
