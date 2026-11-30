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

import { resolveValues, urlValues } from './variaveis';

describe('origem e precedência das variáveis (tarefa 3.6)', () => {
  const hoje = new Date(2026, 10, 29);
  const vars = [
    { key: 'filial', type: 'string', default: 'todas', source: 'url' },
    { key: 'periodo', type: 'dateRange', default: 'thisMonth' },
    { key: 'meta', type: 'number', source: 'url' },
    { key: 'ativo', type: 'boolean', source: 'url' },
    { key: 'lojas', type: 'list', source: 'url' },
    { key: 'segredo', type: 'string' },
  ];

  // Cenário: Link com filial.
  it('URL só para source url, com v.<chave>; lista repetida; número e booleano pelo tipo', () => {
    const url = urlValues(vars, '?v.filial=mga&v.meta=1480000&v.ativo=true&v.lojas=a&v.lojas=b&v.segredo=x&filial=ldb');
    expect(url).toEqual({ filial: 'mga', meta: '1480000', ativo: 'true', lojas: ['a', 'b'] });
    const v = resolveValues(vars, { url }, hoje);
    expect(v).toMatchObject({ filial: 'mga', meta: 1480000, ativo: true, lojas: ['a', 'b'] });
    expect(v.segredo).toBeUndefined();
  });

  // Cenário: Escolha do usuário.
  it('controle, depois hospedeiro, depois URL, depois padrão', () => {
    const url = { filial: 'mga' };
    expect(resolveValues(vars, { url }, hoje).filial).toBe('mga');
    expect(resolveValues(vars, { url, host: { filial: 'ldb' } }, hoje).filial).toBe('ldb');
    expect(resolveValues(vars, { url, host: { filial: 'ldb' }, control: { filial: 'cwb' } }, hoje).filial).toBe('cwb');
    expect(resolveValues(vars, {}, hoje).filial).toBe('todas');
  });

  it('período sai sempre como objeto; valor que não se encaixa cai para a próxima origem', () => {
    expect(resolveValues(vars, { host: { periodo: '2026-10' } }, hoje).periodo).toEqual({ inicio: '2026-10-01', fim: '2026-10-31' });
    expect(resolveValues(vars, { host: { periodo: 'invalido' } }, hoje).periodo).toEqual({ inicio: '2026-11-01', fim: '2026-11-30' });
    expect(resolveValues(vars, { url: { meta: 'abc' } }, hoje).meta).toBeUndefined();
  });
});
