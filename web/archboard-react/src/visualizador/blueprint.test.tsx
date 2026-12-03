// Blueprint no visualizador (add-blueprint, 4.1 e 4.2): eventos de widget entram no grafo, variáveis globais
// mudam e recarregar busca de novo os dados; parâmetros do tenant vêm de /settings/viewer.
import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardViewer, useDashboardVariables } from './DashboardViewer';
import { definicao } from '../../test/apoio';
import type { Dashboard } from '../modelo';

// Widget de teste: mostra a primeira linha e a variável "vendedor"; o botão emite "select" com a linha.
const linha = definicao('linha', ({ data, emit }) => {
  const { values } = useDashboardVariables();
  const r = data.rows?.[0];
  return (
    <div>
      <span data-testid="linha">{`${String(r?.v ?? '')}|${String(values.vendedor ?? '')}`}</span>
      <button onClick={() => emit('select', { vendedor: 'Ana', total: Number(r?.v ?? 0) })}>escolher</button>
    </div>
  );
}, { events: [{ name: 'select', label: 'x' }] });

const painel = (blueprint: Dashboard['blueprint']): Dashboard => ({
  schemaVersion: 1, name: 'P', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200 } },
  variables: [{ key: 'vendedor', type: 'string' }],
  widgets: [{ id: 'w1', type: 'linha', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, data: { dataset: 'vendas', params: { vendedor: '{{vendedor}}' } } }],
  blueprint,
});

function servidor(doc: Dashboard, settings: Record<string, unknown> = {}) {
  const chamadas: string[] = [];
  let n = 0;
  const fetch = vi.fn(async (url: RequestInfo | URL) => {
    const u = String(url);
    chamadas.push(u);
    const json = (b: unknown) => new Response(JSON.stringify(b), { status: 200, headers: { 'Content-Type': 'application/json' } });
    if (u.endsWith('/settings/viewer')) return json(settings);
    if (u.includes('/releases/')) return json({ id: 'r1', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: doc });
    if (u.endsWith('/data')) return json({ fields: [{ field: 'v' }], rows: [{ v: 150000 + n++ }], meta: { cached: false, truncated: false, generatedAt: 'x' } });
    return new Response('{}', { status: 500 });
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (fetch: typeof globalThis.fetch) => render(
  <MantineProvider><ArchBoardProvider baseUrl="/api" widgets={[linha]} fetch={fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider></MantineProvider>,
);
const esperar = (ms = 30) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
const dados = (c: string[]) => c.filter((u) => u.endsWith('/data')).length;

describe('blueprint no visualizador', () => {
  it('evento do widget passa pela condição e grava a variável; os widgets que a usam recarregam', async () => {
    const s = servidor(painel({ nodes: [
      { id: 'n1', kind: 'widget', ref: 'w1', x: 0, y: 0 },
      { id: 'n2', kind: 'condition', expr: 'valor.total > 100000', x: 0, y: 0 },
      { id: 'n3', kind: 'variable', key: 'vendedor', expr: 'valor.vendedor', x: 0, y: 0 },
    ], edges: [{ from: 'n1:select', to: 'n2:in' }, { from: 'n2:true', to: 'n3:set' }] }));
    montar(s.fetch);
    await esperar();
    expect(screen.getByTestId('linha').textContent).toBe('150000|');
    fireEvent.click(screen.getByText('escolher'));
    await esperar();
    expect(screen.getByTestId('linha').textContent).toBe('150001|Ana');
    expect(s.chamadas.filter((u) => u.endsWith('/settings/viewer'))).toHaveLength(1);
  });

  // Cenário: Temporizador recarrega um cartão.
  it('o tick do temporizador recarrega o widget', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const s = servidor(painel({ nodes: [
        { id: 't', kind: 'timer', intervalSeconds: 60, x: 0, y: 0 }, { id: 'k', kind: 'widget', ref: 'w1', x: 0, y: 0 },
      ], edges: [{ from: 't:tick', to: 'k:recarregar' }] }));
      montar(s.fetch);
      await esperar();
      const antes = dados(s.chamadas);
      await act(async () => { await vi.advanceTimersByTimeAsync(60_000); });
      expect(dados(s.chamadas)).toBe(antes + 1);
    } finally {
      vi.useRealTimers();
    }
  });

  it('blueprint desligado no tenant não roda', async () => {
    const s = servidor(painel({ nodes: [
      { id: 'n1', kind: 'widget', ref: 'w1', x: 0, y: 0 }, { id: 'n3', kind: 'variable', key: 'vendedor', expr: 'valor.vendedor', x: 0, y: 0 },
    ], edges: [{ from: 'n1:select', to: 'n3:set' }] }), { 'blueprint.enabled': false });
    montar(s.fetch);
    await esperar();
    fireEvent.click(screen.getByText('escolher'));
    await esperar();
    expect(screen.getByTestId('linha').textContent).toBe('150000|');
  });

  it('os parâmetros do visualizador são pedidos uma vez, também com blueprint', async () => {
    const s = servidor(painel(undefined));
    montar(s.fetch);
    await esperar();
    expect(s.chamadas.filter((u) => u.endsWith('/settings/viewer'))).toHaveLength(1);
  });
});
