// Prévia do dataset gravado (RFC-002, seção 4.1; spec realtime-data, "Prévia de dataset").
import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { PreviaDeDataset } from './PreviaDeDataset';

const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
const esperar = (ms = 30) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });

const montar = (fetch: typeof globalThis.fetch, type: string) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" fetch={fetch}><PreviaDeDataset dataset="erp.metas" type={type} /></ArchBoardProvider>
  </MantineProvider>,
);

describe('prévia de dataset', () => {
  // Cenário: Testar um dataset http.
  it('linhas da versão gravada, com os parâmetros dados', async () => {
    const corpos: unknown[] = [];
    const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      corpos.push({ url: String(url), corpo: JSON.parse(String(init?.body)) });
      return json(200, { fields: [{ field: 'equipe' }, { field: 'meta' }], rows: [{ equipe: 'Norte', meta: 480000 }],
        meta: { cached: false, generatedAt: 'x', truncated: true } });
    }) as unknown as typeof globalThis.fetch;
    montar(fetch, 'http');
    fireEvent.change(screen.getByLabelText(/^Parâmetros/), { target: { value: '{"mes": "2026-11"}' } });
    fireEvent.click(screen.getByTestId('preview-run'));
    await esperar();
    expect(corpos).toEqual([{ url: '/api/datasets/erp.metas/preview', corpo: { params: { mes: '2026-11' } } }]);
    const r = screen.getByTestId('preview-result');
    expect(r.textContent).toContain('Primeiras 1 linhas.');
    expect(r.textContent).toContain('Norte');
    expect(r.textContent).toContain('480000');
  });

  it('erro da execução aparece com a mensagem do servidor; JSON inválido bloqueia', async () => {
    const fetch = (async () => json(400, { code: 'outbound.host-not-allowed', status: 400,
      detail: 'O host api.outra.com não está na lista de hosts permitidos do tenant.' }, 'application/problem+json')) as typeof globalThis.fetch;
    montar(fetch, 'http');
    fireEvent.change(screen.getByLabelText(/^Parâmetros/), { target: { value: '[1]' } });
    expect((screen.getByTestId('preview-run') as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(screen.getByLabelText(/^Parâmetros/), { target: { value: '' } });
    fireEvent.click(screen.getByTestId('preview-run'));
    await esperar();
    expect(screen.getByRole('alert').textContent).toContain('hosts permitidos');
  });

  // Cenário: Prévia de tempo real.
  it('stream: ouve as mensagens pelo canal de prévia e para', async () => {
    let controlador!: ReadableStreamDefaultController<Uint8Array>;
    const enc = new TextEncoder();
    const urls: string[] = [];
    const fetch = (async (url: RequestInfo | URL) => {
      urls.push(String(url));
      const corpo = new ReadableStream<Uint8Array>({ start(c) { controlador = c; } });
      return new Response(corpo, { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
    }) as typeof globalThis.fetch;
    montar(fetch, 'stream');
    fireEvent.click(screen.getByTestId('preview-run'));
    await esperar();
    expect(urls).toEqual(['/api/datasets/erp.metas/preview-stream']);
    await act(async () => {
      controlador.enqueue(enc.encode('event:status\ndata:{"state":"connected"}\n\n'));
      controlador.enqueue(enc.encode('id:1\nevent:data\ndata:{"mode":"replace","rows":[{"pedidos":3415}]}\n\n'));
      await new Promise((r) => setTimeout(r, 30));
    });
    expect(screen.getByText('conectado')).toBeTruthy();
    expect(screen.getByTestId('preview-result').textContent).toContain('{"pedidos":3415}');
    fireEvent.click(screen.getByRole('button', { name: 'Parar' }));
    await esperar();
    expect(screen.queryByTestId('preview-result')).toBeNull();
  });
});
