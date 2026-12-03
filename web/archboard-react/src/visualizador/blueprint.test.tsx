// Blueprint no visualizador (add-blueprint, 4.1 a 4.6): eventos de widget entram no grafo, variáveis globais
// mudam e recarregar busca de novo os dados; parâmetros do tenant vêm de /settings/viewer. Visibilidade sem
// reorganizar a grade, popup de grupo, navegação pelo hospedeiro e mensagem de tempo real.
import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardViewer, useDashboardVariables, type DashboardViewerProps } from './DashboardViewer';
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

const grupo = definicao('group', () => <span data-testid="conteudo-grupo">detalhe</span>);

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

const montar = (fetch: typeof globalThis.fetch, onNavigate?: DashboardViewerProps['onNavigate']) => render(
  <MantineProvider><ArchBoardProvider baseUrl="/api" widgets={[linha, grupo]} fetch={fetch}><DashboardViewer releaseId="r1" onNavigate={onNavigate} /></ArchBoardProvider></MantineProvider>,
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

  // Cenário: Ocultar sem reorganizar.
  it('visibility oculta o widget e o espaço fica na grade; toggle mostra de novo', async () => {
    const doc = painel({ nodes: [
      { id: 'n1', kind: 'widget', ref: 'w1', x: 0, y: 0 }, { id: 'v', kind: 'visibility', targets: ['w2'], x: 0, y: 0 },
    ], edges: [{ from: 'n1:select', to: 'v:toggle' }] });
    doc.widgets!.push({ id: 'w2', type: 'linha', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } } },
      { id: 'w3', type: 'linha', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } } });
    montar(servidor(doc).fetch);
    await esperar();
    const celula = (id: string) => document.querySelector(`[data-cell="${id}"]`)!;
    const lugar = (id: string) => (celula(id).parentElement as HTMLElement).getAttribute('style');
    const antes = lugar('w3');
    fireEvent.click(screen.getAllByText('escolher')[0]!);
    await esperar();
    expect(celula('w2').getAttribute('data-hidden')).toBe('true');
    expect((celula('w2') as HTMLElement).style.visibility).toBe('hidden');
    // A célula continua no DOM e o vizinho não se move.
    expect(lugar('w3')).toBe(antes);
    fireEvent.click(screen.getAllByText('escolher')[0]!);
    await esperar();
    expect(celula('w2').hasAttribute('data-hidden')).toBe(false);
  });

  // Cenário: Popup de grupo.
  it('popup de grupo popupOnly: fora do layout, abre por cima e emite closed ao fechar', async () => {
    const doc = painel({ nodes: [
      { id: 'n1', kind: 'widget', ref: 'w1', x: 0, y: 0 },
      { id: 'p', kind: 'popup', target: { type: 'group', ref: 'g1' }, x: 0, y: 0 },
      { id: 'n3', kind: 'variable', key: 'vendedor', expr: '"fechou"', x: 0, y: 0 },
    ], edges: [{ from: 'n1:select', to: 'p:open' }, { from: 'p:closed', to: 'n3:set' }] });
    doc.widgets!.push({ id: 'g1', type: 'group', typeVersion: 1, popupOnly: true, props: { title: 'Detalhe do vendedor' }, placement: { lg: { x: 0, y: 10, w: 6, h: 6 } } });
    montar(servidor(doc).fetch);
    await esperar();
    expect(screen.queryByTestId('conteudo-grupo')).toBeNull();
    fireEvent.click(screen.getByText('escolher'));
    await esperar();
    expect(screen.getByRole('dialog', { name: 'Detalhe do vendedor' })).toBeTruthy();
    expect(screen.getByTestId('conteudo-grupo')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));
    await esperar(300);
    expect(screen.queryByTestId('conteudo-grupo')).toBeNull();
    expect(screen.getByTestId('linha').textContent).toMatch(/\|fechou$/);
  });

  // Cenário: Navegação pelo hospedeiro.
  it('navigate entrega a rota com os parâmetros calculados ao hospedeiro', async () => {
    const onNavigate = vi.fn();
    montar(servidor(painel({ nodes: [
      { id: 'n1', kind: 'widget', ref: 'w1', x: 0, y: 0 },
      { id: 'g', kind: 'navigate', target: { type: 'route', route: 'cliente', params: { id: 'valor.vendedor' } }, x: 0, y: 0 },
    ], edges: [{ from: 'n1:select', to: 'g:go' }] })).fetch, onNavigate);
    await esperar();
    fireEvent.click(screen.getByText('escolher'));
    await esperar();
    expect(onNavigate).toHaveBeenCalledWith({ kind: 'route', route: 'cliente', params: { id: 'Ana' } });
  });

  // Cenário: Mensagem de tempo real.
  it('stream emite message com a linha que chegou pelo canal do widget', async () => {
    const enc = new TextEncoder();
    let canal!: ReadableStreamDefaultController<Uint8Array>;
    const urls: string[] = [];
    const doc = painel({ nodes: [
      { id: 's', kind: 'stream', ref: 'w1', x: 0, y: 0 }, { id: 'n3', kind: 'variable', key: 'vendedor', expr: 'valor.nome', x: 0, y: 0 },
    ], edges: [{ from: 's:message', to: 'n3:set' }] });
    const fetch = (async (url: RequestInfo | URL) => {
      const u = String(url);
      urls.push(u);
      const json = (st: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: st, headers: { 'Content-Type': t } });
      if (u.endsWith('/settings/viewer')) return json(200, {});
      if (u.includes('/releases/')) return json(200, { id: 'r1', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: doc });
      if (u.endsWith('/data')) return json(400, { code: 'dataset.stream.wrong-type', status: 400, detail: 'x' }, 'application/problem+json');
      if (u.includes('/streams/')) return new Response(new ReadableStream<Uint8Array>({ start(c) { canal = c; } }), { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
      return json(404, {});
    }) as typeof globalThis.fetch;
    const lidos: string[] = [];
    const espiao = definicao('linha', () => { lidos.push(String(useDashboardVariables().values.vendedor ?? '')); return <span />; }, { acceptsStream: true });
    render(<MantineProvider><ArchBoardProvider baseUrl="/api" widgets={[espiao]} fetch={fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider></MantineProvider>);
    await esperar(60);
    expect(urls.filter((u) => u.includes('/streams/'))).toHaveLength(1);
    await act(async () => {
      canal.enqueue(enc.encode('id:1\nevent:data\ndata:{"mode":"append","window":10,"rows":[{"nome":"Bia"},{"nome":"Caio"}]}\n\n'));
      await new Promise((r) => setTimeout(r, 30));
    });
    // Uma mensagem por linha nova, na ordem: a última vence.
    expect(lidos.at(-1)).toBe('Caio');
    // Nenhum canal a mais para o nó.
    expect(urls.filter((u) => u.includes('/streams/'))).toHaveLength(1);
  });
});
