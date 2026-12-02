// Cliente SSE por fetch (ADR-011, adendo, item 4).
import { describe, expect, it } from 'vitest';
import { createApiClient } from './cliente';
import { evento, type StreamEvent } from './sse';

/** Resposta SSE que entrega o texto em pedaços arbitrários. */
function respostaSse(pedacos: string[], status = 200): Response {
  const enc = new TextEncoder();
  const corpo = new ReadableStream<Uint8Array>({
    start(c) {
      pedacos.forEach((p) => c.enqueue(enc.encode(p)));
      c.close();
    },
  });
  return new Response(corpo, { status, headers: { 'Content-Type': 'text/event-stream' } });
}

describe('leitura de SSE', () => {
  it('evento com id, nome e JSON; comentário não é evento', () => {
    expect(evento('id: 7\nevent: data\ndata: {"rows":[1]}')).toEqual({ id: '7', event: 'data', data: { rows: [1] } });
    expect(evento(':')).toBeNull();
    expect(evento('event: status\ndata: texto')).toEqual({ id: undefined, event: 'status', data: 'texto' });
  });

  it('openStream: cabeçalhos, caminho do canal, eventos partidos em pedaços e batimento ignorado', async () => {
    const pedidos: { url: string; headers: Headers }[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), headers: new Headers(init?.headers) });
      return respostaSse(['event:status\ndata:{"state":"conn', 'ected"}\n\n:\n\n', 'id:3\r\nevent:data\r\ndata:{"rows":[{"pedidos":5}]}\r\n\r\n']);
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', token: 'tk', locale: 'pt-BR', fetch });
    const eventos: StreamEvent[] = [];
    await api.openStream({ dataset: 'pedidos.ao-vivo', releaseId: 'r1', widgetId: 'w1' }, (e) => eventos.push(e), { lastEventId: '2' });
    expect(pedidos[0]!.url).toBe('/api/streams/pedidos.ao-vivo?releaseId=r1&widgetId=w1');
    expect(pedidos[0]!.headers.get('Authorization')).toBe('Bearer tk');
    expect(pedidos[0]!.headers.get('Last-Event-ID')).toBe('2');
    expect(eventos).toEqual([
      { id: undefined, event: 'status', data: { state: 'connected' } },
      { id: '3', event: 'data', data: { rows: [{ pedidos: 5 }] } },
    ]);
  });

  it('prévia e telão pelo link usam os caminhos deles', async () => {
    const urls: string[] = [];
    const auth: (string | null)[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      urls.push(String(url));
      auth.push(new Headers(init?.headers).get('Authorization'));
      return respostaSse([]);
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', token: 'tk', fetch });
    await api.openStream({ dataset: 'p.v', preview: true }, () => {});
    await api.forDisplay('tv').openStream({ dataset: 'p.v', releaseId: 'ignorado', widgetId: 'w1' }, () => {});
    expect(urls).toEqual(['/api/datasets/p.v/preview-stream', '/api/display/streams/p.v?widgetId=w1']);
    expect(auth).toEqual(['Bearer tk', 'Display tv']);
    await expect(api.forDisplay('tv').openStream({ dataset: 'p.v', preview: true }, () => {}))
      .rejects.toMatchObject({ code: 'client.display-unsupported' });
  });

  it('recusa do canal vem como o problema do servidor', async () => {
    const fetch = (async () => new Response(JSON.stringify({ code: 'stream.limit.subscriptions', status: 429, detail: 'Limite' }),
      { status: 429, headers: { 'Content-Type': 'application/problem+json' } })) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', fetch });
    await expect(api.openStream({ dataset: 'x', releaseId: 'r', widgetId: 'w' }, () => {}))
      .rejects.toMatchObject({ code: 'stream.limit.subscriptions', status: 429 });
  });
});
