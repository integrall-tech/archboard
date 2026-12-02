// Tempo real no visualizador (add-http-and-stream-datasets, grupo 5): dataset stream descoberto pela recusa de
// /data, um canal por dataset compartilhado, replace no widget com acceptsStream e o indicador ao vivo.
import { describe, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardViewer } from './DashboardViewer';
import { definicao } from '../../test/apoio';
import type { Dashboard } from '../modelo';

const contador = definicao('contador', ({ data }) => <span data-testid="valor">{data.rows?.map((r) => String(r.pedidos)).join(',')}</span>,
  { acceptsStream: true });
const tabela = definicao('tabela', () => <span>tabela</span>);

const painel: Dashboard = {
  schemaVersion: 1, name: 'Telão',
  layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200, md: 996, sm: 768, xs: 480 } },
  widgets: [
    { id: 'c1', type: 'contador', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, data: { dataset: 'pedidos.ao-vivo' } },
    { id: 'c2', type: 'contador', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } }, data: { dataset: 'pedidos.ao-vivo' } },
    { id: 't1', type: 'tabela', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } }, data: { dataset: 'pedidos.ao-vivo' } },
  ],
} as unknown as Dashboard;

const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });

describe('tempo real no visualizador', () => {
  it('recusa de /data abre um canal só; o contador recebe o valor e mostra o indicador; widget sem acceptsStream avisa', async () => {
    const enc = new TextEncoder();
    let canal!: ReadableStreamDefaultController<Uint8Array>;
    const urls: string[] = [];
    const fetch = (async (url: RequestInfo | URL) => {
      const u = String(url);
      urls.push(u);
      if (u.endsWith('/releases/r1')) {
        return json(200, { id: 'r1', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: painel });
      }
      if (u.endsWith('/data')) {
        return json(400, { code: 'dataset.stream.wrong-type', status: 400, detail: 'tempo real' }, 'application/problem+json');
      }
      if (u.includes('/streams/')) {
        return new Response(new ReadableStream<Uint8Array>({ start(c) { canal = c; } }), { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
      }
      return json(404, {});
    }) as typeof globalThis.fetch;
    render(
      <MantineProvider>
        <ArchBoardProvider baseUrl="/api" widgets={[contador, tabela]} fetch={fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider>
      </MantineProvider>,
    );
    await act(async () => { await new Promise((r) => setTimeout(r, 60)); });
    expect(urls.filter((u) => u.includes('/streams/'))).toEqual(['/api/streams/pedidos.ao-vivo?releaseId=r1&widgetId=c1']);
    // /data só uma vez: depois da recusa, o dataset sai das chamadas.
    expect(urls.filter((u) => u.endsWith('/data'))).toHaveLength(1);
    await act(async () => {
      canal.enqueue(enc.encode('event:status\ndata:{"state":"connected"}\n\n'));
      canal.enqueue(enc.encode('id:1\nevent:data\ndata:{"mode":"replace","window":1,"reset":true,"rows":[{"pedidos":3415}],"sampled":false}\n\n'));
      await new Promise((r) => setTimeout(r, 30));
    });
    expect(screen.getAllByTestId('valor').map((v) => v.textContent)).toEqual(['3415', '3415']);
    const vivos = document.querySelectorAll('[data-live="connected"]');
    expect(vivos).toHaveLength(2);
    expect(vivos[0]!.getAttribute('aria-label')).toBe('Ao vivo');
    expect(screen.getByTestId('widget-t1').textContent).toContain('Este widget não mostra dados de tempo real.');
    // Nova mensagem substitui; acima do limite, marcada como amostrada.
    await act(async () => {
      canal.enqueue(enc.encode('id:2\nevent:data\ndata:{"mode":"replace","window":1,"reset":true,"rows":[{"pedidos":3420}],"sampled":true}\n\n'));
      await new Promise((r) => setTimeout(r, 30));
    });
    expect(screen.getAllByTestId('valor')[0]!.textContent).toBe('3420');
    expect(document.querySelector('[data-live="connected"]')!.getAttribute('data-sampled')).toBe('true');
  });
});
