import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { WidgetData } from '../../contrato/widget';
import type { DashboardWidget } from '../../modelo';
import { pivot } from './Pivot';
import fixtures from '../../../../../prototype/fixtures.json';

const norm = (s: string | null | undefined) => (s ?? '').replace(/[  ]/g, ' ');
type Pronto = Extract<WidgetData, { status: 'ready' }>;
const pronto = (rows: Record<string, unknown>[], units: Record<string, string> = {}): Pronto => ({
  status: 'ready', fields: Object.keys(rows[0] ?? {}).map((f) => ({ field: f, unit: units[f] ?? null })), rows, updatedAt: 't',
});
const w = (id: string, type: string, props: Record<string, unknown>, mapping?: Record<string, string>): DashboardWidget =>
  ({ id, type, typeVersion: 1, placement: {}, props, ...(mapping ? { data: { dataset: 'd', mapping } } : { data: { dataset: 'd' } }) });
const exibir = async (wd: DashboardWidget, data: WidgetData, onEvent?: (id: string, e: string, p?: unknown) => void) => {
  render(comProvider(<WidgetFrame widget={wd} data={data} theme={TEMA} onEvent={onEvent} />, builtinWidgets));
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
};
const linhas = () => screen.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell').map((c) => norm(c.textContent)));

describe('ranking', () => {
  // Contrato de telas: ranking-vendedores, 6 linhas, de Ana Prado (R$ 184 mil) a Fábio Lins (R$ 119 mil).
  it('vendedores do maior para o menor, em moeda compacta', async () => {
    const dados = pronto([...fixtures.ranking].reverse(), { total: 'BRL' });
    await exibir(w('ranking-vendedores', 'ranking', { format: 'compact', decimals: 0 }, { category: 'vendedor', value: 'total' }), dados);
    const rows = within(screen.getByTestId('ranking-vendedores')).getAllByRole('row');
    expect(rows).toHaveLength(6);
    expect(norm(rows[0]!.textContent)).toBe('1Ana PradoR$ 184 mil');
    expect(norm(rows[5]!.textContent)).toBe('6Fábio LinsR$ 119 mil');
  });

  it('limite e evento select ao clicar na linha', async () => {
    const onEvent = vi.fn();
    await exibir(w('r', 'ranking', { limit: 2 }, { category: 'vendedor', value: 'total' }), pronto(fixtures.ranking), onEvent);
    const rows = within(screen.getByTestId('r')).getAllByRole('row');
    expect(rows).toHaveLength(2);
    fireEvent.click(rows[1]!);
    expect(onEvent).toHaveBeenCalledWith('r', 'select', { field: 'vendedor', value: 'Bruno Tavares' });
  });

  describe('na ordem recebida', () => {
    const textos = () => within(screen.getByTestId('r')).getAllByRole('row').map((r) => within(r).getAllByRole('cell').map((c) => norm(c.textContent)));
    const ritmo = [
      { lugar: 1, nome: 'Ana', ritmo: 104 },
      { lugar: 2, nome: 'Beto', ritmo: 98 },
      { lugar: 2, nome: 'Caio', ritmo: 98 },
      { lugar: null, nome: 'Média da equipe', ritmo: 95 },
    ];
    const ligacao = { category: 'nome', value: 'ritmo', position: 'lugar' };

    it('empate repete a posição e a linha sem posição fica sem número', async () => {
      await exibir(w('r', 'ranking', { asReceived: true, bars: false, format: 'percent' }, ligacao), pronto(ritmo));
      expect(textos()).toEqual([['1', 'Ana', '104%'], ['2', 'Beto', '98%'], ['2', 'Caio', '98%'], ['', 'Média da equipe', '95%']]);
    });

    it('nome repetido são duas linhas, e sem o papel a posição é a ordem', async () => {
      const dados = pronto([{ nome: 'Ana', ritmo: 91 }, { nome: 'Ana', ritmo: 104 }]);
      await exibir(w('r', 'ranking', { asReceived: true, bars: false }, { category: 'nome', value: 'ritmo' }), dados);
      expect(textos()).toEqual([['1', 'Ana', '91'], ['2', 'Ana', '104']]);
    });

    it('linha sem valor fica no lugar dela, com travessão', async () => {
      const dados = pronto([{ nome: 'Ana', ritmo: null }, { nome: 'Beto', ritmo: 98 }]);
      await exibir(w('r', 'ranking', { asReceived: true, bars: false, limit: 5 }, { category: 'nome', value: 'ritmo' }), dados);
      expect(textos()).toEqual([['1', 'Ana', '—'], ['2', 'Beto', '98']]);
    });

    it('desligada, soma, ordena e numera mesmo com a posição ligada', async () => {
      await exibir(w('r', 'ranking', { bars: false }, ligacao), pronto([{ lugar: 9, nome: 'Ana', ritmo: 40 }, { lugar: 8, nome: 'Beto', ritmo: 60 }, { lugar: 7, nome: 'Ana', ritmo: 50 }]));
      expect(textos()).toEqual([['1', 'Ana', '90'], ['2', 'Beto', '60']]);
    });
  });
});

describe('teclado', () => {
  it('linha do ranking com foco emite select com Enter e com Espaço', async () => {
    const onEvent = vi.fn();
    await exibir(w('r', 'ranking', {}, { category: 'vendedor', value: 'total' }), pronto(fixtures.ranking), onEvent);
    const linha = within(screen.getByTestId('r')).getAllByRole('row')[0]!;
    expect(linha.tabIndex).toBe(0);
    fireEvent.keyDown(linha, { key: 'Enter' });
    fireEvent.keyDown(linha, { key: ' ' });
    fireEvent.keyDown(linha, { key: 'a' });
    expect(onEvent).toHaveBeenCalledTimes(2);
    expect(onEvent).toHaveBeenLastCalledWith('r', 'select', { field: 'vendedor', value: 'Ana Prado' });
  });
});

describe('data-table', () => {
  const dados = pronto([{ cliente: 'Beta', total: 300 }, { cliente: 'Alfa', total: 1200.5 }, { cliente: 'Gama', total: 50 }], { total: 'BRL' });

  it('colunas dos dados, números alinhados e formatados pela coluna configurada', async () => {
    await exibir(w('t', 'data-table', { columns: [{ field: 'cliente', label: 'Cliente' }, { field: 'total', label: 'Total', format: 'currency' }] }), dados);
    expect(screen.getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['Cliente', 'Total']);
    expect(linhas()).toEqual([['Beta', 'R$ 300,00'], ['Alfa', 'R$ 1.200,50'], ['Gama', 'R$ 50,00']]);
  });

  it('ordena pelo cabeçalho, numérico, e informa aria-sort', async () => {
    await exibir(w('t', 'data-table', {}), dados);
    fireEvent.click(screen.getByRole('button', { name: 'Ordenar por total' }));
    const th = screen.getAllByRole('columnheader')[1]!;
    const ordem = () => linhas().map((l) => l[0]);
    const primeira = ordem();
    expect(['ascending', 'descending']).toContain(th.getAttribute('aria-sort'));
    expect(primeira).toEqual(th.getAttribute('aria-sort') === 'ascending' ? ['Gama', 'Beta', 'Alfa'] : ['Alfa', 'Beta', 'Gama']);
  });

  it('pagina conforme pageSize', async () => {
    await exibir(w('t', 'data-table', { pageSize: 2 }), dados);
    expect(linhas()).toHaveLength(2);
    fireEvent.click(screen.getByRole('button', { name: 'Página 2' }));
    expect(linhas()).toEqual([['Gama', '50']]);
    expect(screen.getByText('3 linhas')).toBeTruthy();
  });

  it('data pelo tipo do campo, e o select com o valor original', async () => {
    const onEvent = vi.fn();
    const saida = new Date(2026, 11, 13, 16, 17, 47).toISOString();
    await exibir(w('t', 'data-table', { columns: [{ field: 'dia' }, { field: 'saidaEm' }, { field: 'texto' }] }), { status: 'ready', updatedAt: 't',
      fields: [{ field: 'dia', type: 'date' }, { field: 'saidaEm', type: 'datetime' }, { field: 'texto', type: 'string' }],
      rows: [{ dia: '2026-12-13', saidaEm: saida, texto: '2026-12-13' }, { dia: 'ontem', saidaEm: null, texto: '' }] }, onEvent);
    expect(linhas()).toEqual([['13/12/2026', '13/12/2026, 16:17', '2026-12-13'], ['ontem', '', '']]);
    fireEvent.click(screen.getByText('13/12/2026, 16:17'));
    expect(onEvent).toHaveBeenCalledWith('t', 'select', { field: 'saidaEm', value: saida });
  });

  it('clique na célula emite select com o campo e o valor', async () => {
    const onEvent = vi.fn();
    await exibir(w('t', 'data-table', {}), dados, onEvent);
    fireEvent.click(screen.getByText('Alfa'));
    expect(onEvent).toHaveBeenCalledWith('t', 'select', { field: 'cliente', value: 'Alfa' });
  });
});

describe('pivot', () => {
  const dados = [
    { regiao: 'Sul', mes: 'jan', v: 10 }, { regiao: 'Sul', mes: 'fev', v: 5 },
    { regiao: 'Norte', mes: 'jan', v: 7 }, { regiao: 'Sul', mes: 'jan', v: 1 },
  ];
  it('soma por célula, com totais de linha e coluna', () => {
    expect(pivot(dados, ['regiao'], 'mes', 'v')).toEqual({
      columns: ['jan', 'fev'],
      rows: [{ labels: ['Sul'], cells: [11, 5], total: 16 }, { labels: ['Norte'], cells: [7, null], total: 7 }],
      columnTotals: [18, 5],
      total: 23,
    });
  });

  it('desenha cabeçalho, células e a linha de total', async () => {
    await exibir(w('p', 'pivot', { format: 'integer' }, { rows: 'regiao', columns: 'mes', value: 'v' }), pronto(dados));
    expect(screen.getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['regiao', 'jan', 'fev', 'Total']);
    const rows = screen.getAllByRole('row').map((r) => within(r).queryAllByRole('cell').map((c) => c.textContent));
    expect(rows.slice(1)).toEqual([['Sul', '11', '5', '16'], ['Norte', '7', '', '7'], ['Total', '18', '5', '23']]);
  });
});
