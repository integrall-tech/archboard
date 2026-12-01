import { describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import * as echarts from 'echarts/core';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { WidgetData } from '../../contrato/widget';
import type { DashboardWidget } from '../../modelo';
import { buildChart, tabular, type ChartType } from './opcoes';
import fixtures from '../../../../../prototype/fixtures.json';

const norm = (s: string | null | undefined) => (s ?? '').replace(/[  ]/g, ' ');
type Pronto = Extract<WidgetData, { status: 'ready' }>;
const pronto = (rows: Record<string, unknown>[], units: Record<string, string> = {}): Pronto => ({
  status: 'ready', fields: Object.keys(rows[0] ?? {}).map((f) => ({ field: f, unit: units[f] ?? null })), rows, updatedAt: 't',
});
const exibir = async (w: DashboardWidget, data: WidgetData, onEvent?: (id: string, e: string, p?: unknown) => void) => {
  render(comProvider(<WidgetFrame widget={w} data={data} theme={TEMA} onEvent={onEvent} />, builtinWidgets));
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
};
const w = (id: string, type: string, props: Record<string, unknown>, mapping: Record<string, string>): DashboardWidget =>
  ({ id, type, typeVersion: 1, placement: {}, props, data: { dataset: 'd', mapping } });

const porDia = pronto(fixtures.porDia, { valor: 'BRL' });
const porFamilia = pronto(fixtures.porFamilia, { valor: 'BRL' });
const metas = pronto(fixtures.metas, { realizado: 'BRL', meta: 'BRL' });
const ctx = { locale: 'pt-BR', targetLabel: 'Meta' };

describe('cada tipo de gráfico', () => {
  const casos: [ChartType, WidgetData, Record<string, string>][] = [
    ['line', porDia, { category: 'dia', value: 'valor' }],
    ['area', porDia, { category: 'dia', value: 'valor' }],
    ['column', porFamilia, { category: 'familia', value: 'valor' }],
    ['bar', metas, { category: 'supervisor', value: 'realizado', target: 'meta' }],
    ['stacked', metas, { category: 'supervisor', value: 'realizado,meta' }],
    ['grouped', metas, { category: 'supervisor', value: 'realizado,meta' }],
    ['pie', porFamilia, { category: 'familia', value: 'valor' }],
    ['donut', porFamilia, { category: 'familia', value: 'valor' }],
    ['radar', metas, { category: 'supervisor', value: 'realizado,meta' }],
    ['scatter', metas, { x: 'meta', y: 'realizado' }],
    ['funnel', porFamilia, { category: 'familia', value: 'valor' }],
    ['combo', metas, { category: 'supervisor', value: 'realizado', line: 'meta' }],
  ];
  it.each(casos)('%s desenha em SVG, com role img e resumo', async (type, data, mapping) => {
    await exibir(w('g', type, { title: 'Vendas', format: 'currency', decimals: 0 }, mapping), data);
    const img = screen.getByRole('img');
    expect(img.getAttribute('aria-label')).toMatch(/^Vendas: \d+ itens; maior valor R\$/);
    expect(img.querySelector('svg')).not.toBeNull();
    expect(screen.getByTestId('widget-g').dataset.state).toBe('ready');
  });
});

describe('valores do contrato de telas', () => {
  // Cenário: Leitor de tela (chart-por-dia: 14 pontos, pico de R$ 61 mil).
  it('linha do faturamento por dia: resumo com 14 pontos, maior e menor valor', async () => {
    await exibir(w('chart-por-dia', 'line', { title: 'Faturamento por dia', format: 'currency', decimals: 0 }, { category: 'dia', value: 'valor' }), porDia);
    expect(norm(screen.getByRole('img').getAttribute('aria-label'))).toBe('Faturamento por dia: 14 itens; maior valor R$ 61.300, menor R$ 28.400.');
  });

  it('rosca por família: rótulos com o percentual de cada fatia', () => {
    const b = buildChart('donut', {}, { ...porFamilia, mapping: { category: ['familia'], value: ['valor'] } }, ctx);
    const s = (b.option.series as { data: { name: string; value: number }[]; label: { formatter: (p: unknown) => string } }[])[0]!;
    expect(s.data.map((d) => s.label.formatter(d))).toEqual(['Bebidas 34%', 'Frios 23%', 'Mercearia 21%', 'Limpeza 12%', 'Congelados 10%']);
  });

  it('rosca em cartão estreito: rótulos presos à borda, sem sair do cartão', () => {
    const mapa = { ...porFamilia, mapping: { category: ['familia'], value: ['valor'] } };
    const rotulo = (largura: number) => ((buildChart('donut', {}, mapa, { ...ctx, width: largura }).option.series as { label: Record<string, unknown> }[])[0]!.label);
    expect(rotulo(290)).toMatchObject({ alignTo: 'edge', overflow: 'break' });
    expect(rotulo(800).alignTo).toBeUndefined();
  });

  it('barras com meta: rótulo com o percentual da meta e marca de meta', () => {
    const b = buildChart('bar', {}, { ...metas, mapping: { category: ['supervisor'], value: ['realizado'], target: ['meta'] } }, ctx);
    const [real, meta] = b.option.series as { type: string; data: number[]; label?: { formatter: (p: unknown) => string } }[];
    expect(real!.data.map((v, i) => real!.label!.formatter({ dataIndex: i, value: v }))).toEqual(['86%', '95%', '77%', '91%']);
    expect(meta!.type).toBe('scatter');
    expect(meta!.data).toEqual([480000, 410000, 390000, 200000]);
  });
});

describe('opções', () => {
  it('com a dimensão series, uma série por valor da dimensão', () => {
    const d = pronto([{ m: 'jan', f: 'A', v: 1 }, { m: 'jan', f: 'B', v: 2 }, { m: 'fev', f: 'A', v: 3 }]);
    expect(tabular(d, 'm', ['v'], 'f')).toEqual({ categories: ['jan', 'fev'], series: [{ name: 'A', values: [1, 3] }, { name: 'B', values: [2, null] }] });
  });

  it('stacked em 100% normaliza cada categoria', () => {
    const d = pronto([{ c: 'x', a: 1, b: 3 }]);
    const b = buildChart('stacked', { percent: true }, { ...d, mapping: { category: ['c'], value: ['a', 'b'] } }, ctx);
    expect((b.option.series as { data: number[]; stack: string }[]).map((s) => [s.stack, s.data[0]])).toEqual([['total', 25], ['total', 75]]);
  });

  it('legenda automática só com mais de uma série', () => {
    const uma = buildChart('line', {}, { ...porDia, mapping: { category: ['dia'], value: ['valor'] } }, ctx);
    const duas = buildChart('grouped', {}, { ...metas, mapping: { category: ['supervisor'], value: ['realizado', 'meta'] } }, ctx);
    const fixa = buildChart('line', { legend: 'true' }, { ...porDia, mapping: { category: ['dia'], value: ['valor'] } }, ctx);
    expect([uma, duas, fixa].map((b) => (b.option.legend as { show: boolean }).show)).toEqual([false, true, true]);
  });

  it('combo com eixo secundário põe as linhas no segundo eixo', () => {
    const b = buildChart('combo', { secondaryAxis: true }, { ...metas, mapping: { category: ['supervisor'], value: ['realizado'], line: ['meta'] } }, ctx);
    expect((b.option.series as { type: string; yAxisIndex?: number }[]).map((s) => [s.type, s.yAxisIndex])).toEqual([['bar', undefined], ['line', 1]]);
  });
});

// Cenário: Clique numa fatia.
describe('evento select', () => {
  it('clicar na fatia Bebidas emite select com o campo e o valor', async () => {
    const onEvent = vi.fn();
    await exibir(w('chart-por-familia', 'donut', {}, { category: 'familia', value: 'valor' }), porFamilia, onEvent);
    const chart = echarts.getInstanceByDom(screen.getByRole('img').firstElementChild as HTMLElement)!;
    // Clique sintético sobre a fatia: o mesmo caminho do evento do zrender.
    const zr = chart.getZr() as unknown as { storage: { getDisplayList: () => { type: string }[] }; handler: { dispatchToElement: (t: unknown, e: string, ev: unknown) => void } };
    const fatias = zr.storage.getDisplayList().filter((el) => el.type === 'sector');
    act(() => zr.handler.dispatchToElement({ target: fatias[0], topTarget: fatias[0] }, 'click', { zrX: 0, zrY: 0 }));
    expect(onEvent).toHaveBeenCalledWith('chart-por-familia', 'select', { field: 'familia', value: 'Bebidas' });
  });
});
