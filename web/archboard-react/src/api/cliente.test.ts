import { describe, expect, it, vi } from 'vitest';
import { createApiClient, problemMessage } from './cliente';
import { ArchBoardProblem, CLIENT_ERROR } from './problema';
import { createTranslator } from '../i18n/i18n';

const json = (status: number, body: unknown, type = 'application/json') =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });

const capturar = (resposta: () => Response | Promise<Response>) => {
  const chamadas: { url: string; init: RequestInit }[] = [];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    chamadas.push({ url: String(url), init: init ?? {} });
    return resposta();
  }) as unknown as typeof globalThis.fetch;
  return { fetch, chamadas };
};

const erroDe = async (p: Promise<unknown>) => {
  try {
    await p;
  } catch (e) {
    return e;
  }
  throw new Error('esperava erro');
};

describe('cliente da API (tarefa 1.4)', () => {
  it('manda token, idioma e corpo; só chaves e parâmetros no /data', async () => {
    const { fetch, chamadas } = capturar(() => json(200, { fields: [], rows: [], meta: { cached: false, truncated: false, generatedAt: 'x' } }));
    const api = createApiClient({ baseUrl: '/api/archboard/v1/', token: async () => 'tk', locale: 'es', fetch });

    await api.queryData({ releaseId: 'r1', widgetId: 'w1', dataset: 'vendas.total', params: { periodo: { inicio: '2026-11-01' } } });

    const [c] = chamadas;
    expect(c!.url).toBe('/api/archboard/v1/data');
    expect(c!.init.method).toBe('POST');
    const h = c!.init.headers as Record<string, string>;
    expect(h.Authorization).toBe('Bearer tk');
    expect(h['Accept-Language']).toBe('es');
    expect(JSON.parse(String(c!.init.body))).toEqual({ releaseId: 'r1', widgetId: 'w1', dataset: 'vendas.total', params: { periodo: { inicio: '2026-11-01' } } });
  });

  it('busca a publicação pelo id e pelo slot, com escape', async () => {
    const { fetch, chamadas } = capturar(() => json(200, { id: 'r1', document: { schemaVersion: 1 } }));
    const api = createApiClient({ baseUrl: 'https://bi.exemplo/api', fetch });
    await api.getRelease('a/b');
    await api.getReleaseInSlot('home & loja');
    expect(chamadas.map((c) => c.url)).toEqual(['https://bi.exemplo/api/releases/a%2Fb', 'https://bi.exemplo/api/releases?slot=home%20%26%20loja']);
    expect((chamadas[0]!.init.headers as Record<string, string>).Authorization).toBeUndefined();
  });

  it('problem+json vira ArchBoardProblem com code, detail e extensões', async () => {
    const { fetch } = capturar(() => json(400, {
      type: 'about:blank', title: 'Bad Request', status: 400, code: 'data.param.reserved',
      detail: 'O parâmetro tenantId é definido pelo servidor.', name: 'tenantId',
    }, 'application/problem+json'));
    const e = await erroDe(createApiClient({ baseUrl: '/x', fetch }).queryData({ widgetId: 'w', dataset: 'd' }));

    expect(e).toBeInstanceOf(ArchBoardProblem);
    const p = e as ArchBoardProblem;
    expect(p.status).toBe(400);
    expect(p.code).toBe('data.param.reserved');
    expect(p.extensions).toEqual({ name: 'tenantId' });
    expect(p.fromClient).toBe(false);
    expect(problemMessage(p, createTranslator().t)).toBe('O parâmetro tenantId é definido pelo servidor.');
  });

  it('erro sem problem+json vira client.http com o status', async () => {
    const { fetch } = capturar(() => new Response('<html>502</html>', { status: 502, headers: { 'Content-Type': 'text/html' } }));
    const p = await erroDe(createApiClient({ baseUrl: '/x', fetch }).getRelease('r')) as ArchBoardProblem;
    expect(p.code).toBe(CLIENT_ERROR.HTTP);
    expect(p.status).toBe(502);
    expect(problemMessage(p, createTranslator('en-US').t)).toBe('The server responded with status 502.');
  });

  it('falha de rede vira client.network; abortar continua sendo abortar', async () => {
    const rede = capturar(() => { throw new TypeError('Failed to fetch'); });
    const p = await erroDe(createApiClient({ baseUrl: '/x', fetch: rede.fetch }).getRelease('r')) as ArchBoardProblem;
    expect(p.code).toBe(CLIENT_ERROR.NETWORK);
    expect(problemMessage(p, createTranslator('es').t)).toMatch(/servidor/);

    const ctl = new AbortController();
    const abortado = capturar(() => { ctl.abort(); throw new DOMException('aborted', 'AbortError'); });
    const e = await erroDe(createApiClient({ baseUrl: '/x', fetch: abortado.fetch }).getRelease('r', { signal: ctl.signal }));
    expect(e).not.toBeInstanceOf(ArchBoardProblem);
  });

  it('sucesso com corpo que não é JSON vira client.invalid-response', async () => {
    const { fetch } = capturar(() => new Response('ok', { status: 200 }));
    const p = await erroDe(createApiClient({ baseUrl: '/x', fetch }).getRelease('r')) as ArchBoardProblem;
    expect(p.code).toBe(CLIENT_ERROR.INVALID_RESPONSE);
  });

  it('rascunho: lê com a revisão, grava com If-Match e o conflito vira dashboard.conflict', async () => {
    const rascunho = { id: 'd1', name: 'Vendas', revision: 'abc', document: { schemaVersion: 1 } };
    let n = 0;
    const { fetch, chamadas } = capturar(() => (n++ < 2 ? json(200, rascunho)
      : json(409, { code: 'dashboard.conflict', status: 409, detail: 'O painel foi alterado.', id: 'd1' }, 'application/problem+json')));
    const api = createApiClient({ baseUrl: '/api', fetch });

    expect((await api.getDashboard('d1')).revision).toBe('abc');
    await api.saveDashboard('d1', { schemaVersion: 1 }, 'abc');
    expect(chamadas[1]!.init.method).toBe('PUT');
    expect((chamadas[1]!.init.headers as Record<string, string>)['If-Match']).toBe('"abc"');
    expect(JSON.parse(String(chamadas[1]!.init.body))).toEqual({ schemaVersion: 1 });

    const e = await erroDe(api.saveDashboard('d1', {}, 'velha'));
    expect(e).toBeInstanceOf(ArchBoardProblem);
    expect((e as ArchBoardProblem).code).toBe('dashboard.conflict');
    expect((e as ArchBoardProblem).status).toBe(409);
  });

  it('parâmetros efetivos do editor', async () => {
    const { fetch, chamadas } = capturar(() => json(200, { 'editor.undo-steps': 100 }));
    const api = createApiClient({ baseUrl: '/api', fetch });
    expect(await api.getEditorSettings()).toEqual({ 'editor.undo-steps': 100 });
    expect(chamadas[0]!.url).toBe('/api/settings/effective');
  });
});

describe('versões, publicações e destinos', () => {
  it('monta método, caminho e corpo de cada chamada', async () => {
    const pedidos: [string, string, unknown][] = [];
    const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push([init?.method ?? 'GET', String(url), init?.body ? JSON.parse(String(init.body)) : undefined]);
      return new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
    }) as unknown as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', fetch });
    await api.listVersions('d 1');
    await api.createVersion('d1', 'Antes');
    await api.createVersion('d1', undefined);
    await api.restoreVersion('d1', 3);
    await api.listReleases('d1');
    await api.publish('d1', [{ slot: 'home', role: null, userId: null }]);
    await api.revertRelease('d1', 'r/2');
    await api.searchTargets('role', 'sup er');
    expect(pedidos).toEqual([
      ['GET', '/api/dashboards/d%201/versions', undefined],
      ['POST', '/api/dashboards/d1/versions', { label: 'Antes' }],
      ['POST', '/api/dashboards/d1/versions', {}],
      ['POST', '/api/dashboards/d1/versions/3/restore', undefined],
      ['GET', '/api/dashboards/d1/releases', undefined],
      ['POST', '/api/dashboards/d1/releases', { targets: [{ slot: 'home', role: null, userId: null }] }],
      ['POST', '/api/dashboards/d1/releases/r%2F2/revert', undefined],
      ['GET', '/api/release-targets?kind=role&q=sup+er', undefined],
    ]);
  });
});

describe('arquivos do tenant (RFC-003, seção 4)', () => {
  it('lista, envia pelo corpo, lê como Blob e apaga; recusa vira problema', async () => {
    const pedidos: { url: string; method: string; ct: string | null }[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), method: init?.method ?? 'GET', ct: new Headers(init?.headers).get('Content-Type') });
      if (String(url).endsWith('/assets/svg')) {
        return new Response('{"code":"asset.type.not-allowed","title":"t"}', { status: 415, headers: { 'Content-Type': 'application/problem+json' } });
      }
      if (String(url).endsWith('/assets/a1') && init?.method === 'GET') return new Response(new Uint8Array([1, 2, 3]), { status: 200 });
      if (init?.method === 'DELETE') return new Response(null, { status: 204 });
      return new Response('{"id":"a1"}', { status: init?.method === 'POST' ? 201 : 200, headers: { 'Content-Type': 'application/json' } });
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', token: 'tk', fetch });
    await api.listAssets();
    expect((await api.uploadAsset(new Blob([new Uint8Array([1])]), 'meu logo.png')).id).toBe('a1');
    expect(new Uint8Array(await (await api.getAssetContent('a1')).arrayBuffer())).toEqual(new Uint8Array([1, 2, 3]));
    await api.deleteAsset('a1');
    await expect(api.getAssetContent('svg')).rejects.toMatchObject({ code: 'asset.type.not-allowed', status: 415 });
    expect(pedidos.map((p) => `${p.method} ${p.url} ${p.ct ?? ''}`.trim())).toEqual([
      'GET /api/assets', 'POST /api/assets?name=meu+logo.png application/octet-stream', 'GET /api/assets/a1', 'DELETE /api/assets/a1',
      'GET /api/assets/svg']);
  });

  it('no cliente do telão, a imagem vem de /display/assets com Authorization: Display', async () => {
    const pedidos: { url: string; auth: string | null }[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), auth: new Headers(init?.headers).get('Authorization') });
      return new Response(new Uint8Array([1]), { status: 200 });
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', token: 'usuario', fetch }).forDisplay('tk');
    await api.getAssetContent('a1');
    expect(pedidos).toEqual([{ url: '/api/display/assets/a1', auth: 'Display tk' }]);
    await expect(api.listAssets()).rejects.toMatchObject({ code: 'client.display-unsupported' });
    await expect(api.uploadAsset(new Blob([]), 'x')).rejects.toMatchObject({ code: 'client.display-unsupported' });
  });
});

describe('cliente da exibição por link (ADR-024)', () => {
  it('publicação e dados com Authorization: Display; o resto é recusado sem ir ao servidor', async () => {
    const pedidos: { url: string; auth: string | null }[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), auth: new Headers(init?.headers).get('Authorization') });
      return new Response('{"id":"r1"}', { status: 200, headers: { 'Content-Type': 'application/json' } });
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api/', token: 'usuario', fetch }).forDisplay('tk');
    await api.getRelease('outra');
    await api.queryData({ widgetId: 'w1', dataset: 'x' } as never);
    await api.getViewerSettings();
    expect(pedidos).toEqual([{ url: '/api/display/release', auth: 'Display tk' }, { url: '/api/display/data', auth: 'Display tk' },
      { url: '/api/display/settings', auth: 'Display tk' }]);
    await expect(api.listDashboards()).rejects.toMatchObject({ code: 'client.display-unsupported' });
    expect(pedidos).toHaveLength(3);
  });

  it('gestão dos links nas rotas da publicação', async () => {
    const pedidos: string[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push(`${init?.method} ${String(url)}`);
      return init?.method === 'DELETE' ? new Response(null, { status: 204 })
        : new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
    }) as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', fetch });
    await api.listDisplayLinks('d 1', 'r1');
    await api.revokeDisplayLink('d 1', 'r1', 'l1');
    expect(pedidos).toEqual(['GET /api/dashboards/d%201/releases/r1/display-links', 'DELETE /api/dashboards/d%201/releases/r1/display-links/l1']);
  });
});

// add-design-assistant, grupo 4: sessões do assistente (RFC-004, seção 2.3).
describe('assistente no cliente da API', () => {
  it('mensagem por POST em SSE com corpo; conversa inexistente vira null; recusa com código', async () => {
    const pedidos: { url: string; init?: RequestInit }[] = [];
    const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), init });
      const u = String(url);
      if (u.includes('?dashboardId=')) return new Response(null, { status: 204 });
      if (u.endsWith('/messages')) {
        return new Response('event:text\ndata:{"delta":"Olá"}\n\nevent:done\ndata:{"tokens":5,"toolCalls":0}\n\n',
          { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
      }
      return new Response(JSON.stringify({ code: 'assistant.disabled', status: 403 }), { status: 403, headers: { 'Content-Type': 'application/problem+json' } });
    }) as unknown as typeof globalThis.fetch;
    const api = createApiClient({ baseUrl: '/api', locale: 'pt-BR', fetch });

    expect(await api.getAssistantSession('d 1')).toBeNull();
    expect(pedidos[0]!.url).toBe('/api/assistant/sessions?dashboardId=d%201');

    const eventos: unknown[] = [];
    await api.sendAssistantMessage('s1', { text: 'Oi', selection: ['w1'] }, (e) => eventos.push(e));
    expect(eventos).toEqual([{ type: 'text', delta: 'Olá' }, { type: 'done', tokens: 5, toolCalls: 0 }]);
    const envio = pedidos[1]!;
    expect(envio.url).toBe('/api/assistant/sessions/s1/messages');
    expect(envio.init?.method).toBe('POST');
    expect(JSON.parse(String(envio.init?.body))).toEqual({ text: 'Oi', selection: ['w1'] });
    expect((envio.init?.headers as Record<string, string>)['Content-Type']).toBe('application/json');

    const p = await api.createAssistantSession('d1', []).catch((e: unknown) => e) as ArchBoardProblem;
    expect(p.code).toBe('assistant.disabled');
    expect(p.status).toBe(403);
  });
});
