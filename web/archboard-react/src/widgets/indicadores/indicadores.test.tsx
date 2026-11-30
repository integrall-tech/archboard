import { describe, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { WidgetData } from '../../contrato/widget';
import type { DashboardWidget } from '../../modelo';
import ptBR from '../../i18n/mensagens/pt-BR.json';

const norm = (s: string | null | undefined) => (s ?? '').replace(/[  ]/g, ' ');
const pronto = (rows: Record<string, unknown>[], units: Record<string, string> = {}): WidgetData => ({
  status: 'ready', fields: Object.keys(rows[0] ?? {}).map((f) => ({ field: f, unit: units[f] ?? null })), rows, updatedAt: 't',
});
const widget = (id: string, type: string, props: Record<string, unknown>, mapping?: Record<string, string>): DashboardWidget => ({
  id, type, typeVersion: 1, placement: {}, props, ...(mapping ? { data: { dataset: 'd', mapping } } : {}),
});
const exibir = async (w: DashboardWidget, data: WidgetData) => {
  render(comProvider(<WidgetFrame widget={w} data={data} theme={TEMA} />, builtinWidgets));
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
};

describe('kpi-card', () => {
  // Cenários: Faturamento; Conteúdo identificado pelo id.
  it('faturamento em moeda, com variação e texto da comparação', async () => {
    await exibir(
      widget('kpi-faturamento', 'kpi-card', { title: 'Faturamento', format: 'currency', decimals: 0, compareLabel: 'vs. outubro' }, { value: 'total', compare: 'totalAnterior' }),
      pronto([{ total: 1284300, totalAnterior: 1184779 }], { total: 'BRL', totalAnterior: 'BRL' }),
    );
    const el = screen.getByTestId('kpi-faturamento');
    expect(norm(el.textContent)).toContain('R$ 1.284.300');
    expect(norm(el.textContent)).toContain('▲ 8,4% vs. outubro');
    expect(el.textContent).toContain('Faturamento');
  });

  // Cenário: Positivação em queda.
  it('percentual com diferença em pontos percentuais, em queda', async () => {
    await exibir(widget('kpi-positivacao', 'kpi-card', { format: 'percent' }, { value: 'positivacao', compare: 'anterior' }),
      pronto([{ positivacao: 71, anterior: 72.8 }]));
    const el = screen.getByTestId('kpi-positivacao');
    expect(el.textContent).toContain('71%');
    expect(el.textContent).toContain('▼ 1,8 p.p.');
  });

  it('pedidos inteiros, sem comparação', async () => {
    await exibir(widget('kpi-pedidos', 'kpi-card', { format: 'integer' }, { value: 'pedidos' }), pronto([{ pedidos: 3412 }]));
    expect(screen.getByTestId('kpi-pedidos').textContent).toBe('3.412');
  });

  // Cenário: Campo ausente.
  it('sem o campo do valor, mostra o aviso de configuração no lugar do conteúdo', async () => {
    await exibir(widget('k', 'kpi-card', {}, { value: 'total' }), pronto([{ outro: 1 }]));
    expect(screen.getByTestId('widget-k').dataset.state).toBe('needs-config');
    expect(screen.getByTestId('widget-k').textContent).toBe('Configure os dados deste widget: falta Valor.');
    expect(screen.queryByTestId('k')).toBeNull();
  });
});

describe('gauge e ring-progress', () => {
  const metas = pronto([
    { supervisor: 'Norte', realizado: 412000, meta: 480000 }, { supervisor: 'Sul', realizado: 388500, meta: 410000 },
    { supervisor: 'Oeste', realizado: 301800, meta: 390000 }, { supervisor: 'Centro', realizado: 182000, meta: 200000 },
  ], { realizado: 'BRL', meta: 'BRL' });

  // Cenário: Medidor da meta.
  it.each(['gauge', 'ring-progress'])('%s soma as linhas e mostra o percentual da meta', async (type) => {
    await exibir(widget('gauge-meta', type, { format: 'currency', decimals: 0 }, { value: 'realizado', target: 'meta' }), metas);
    const texto = norm(screen.getByTestId('gauge-meta').textContent);
    expect(texto).toContain('86,8%');
    expect(texto).toContain('da meta de R$ 1.480.000');
  });

  it('sem meta, usa o máximo', async () => {
    await exibir(widget('g', 'gauge', { max: 200 }), pronto([{ value: 50 }]));
    expect(screen.getByTestId('g').textContent).toBe('25%');
  });
});

describe('counter', () => {
  it('mostra o valor somado; o leitor de tela recebe o valor final', async () => {
    await exibir(widget('kpi-ao-vivo', 'counter', {}, { value: 'pedidos' }), pronto([{ pedidos: 3000 }, { pedidos: 412 }]));
    expect(screen.getByTestId('kpi-ao-vivo').textContent).toContain('3.412');
  });
});

describe('catálogo', () => {
  it('todo widget do catálogo tem nome, descrição para a IA, rótulos de papéis e de campos nos pacotes de idioma', () => {
    const chaves = new Set(Object.keys(ptBR));
    for (const d of builtinWidgets) {
      const textos = [d.name, d.aiDescription, ...(d.dataContract?.roles.map((r) => r.label) ?? []),
        ...d.configSchema.tabs.flatMap((t) => [t.label, ...t.fields.flatMap((f) => [f.label, ...(f.options?.map((o) => o.label) ?? [])])]),
        ...d.events.map((e) => e.label)];
      for (const t of textos) expect(typeof t === 'string' && chaves.has(t), `${d.type}: ${String(t)}`).toBe(true);
    }
  });
});
