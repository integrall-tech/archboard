// Tarefa 5.3 (ADR-024): exibição pelo link, com o token só no cabeçalho, tela inteira e aviso de acesso encerrado.
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardDisplay, tokenFromHash } from './DashboardDisplay';
import { definicao } from '../../test/apoio';
import { CURSOR_PARADO_MS } from './canvas';
import type { Dashboard } from '../modelo';

const valor = definicao('valor', ({ data }) => <span data-testid="valor">{data.rows?.map((r) => String(r.v)).join(',')}</span>);

const telao: Dashboard = {
  schemaVersion: 1, name: 'Telão',
  layout: { mode: 'canvas', width: 1920, height: 1080, fit: 'contain' },
  variables: [{ key: 'filial', type: 'string', default: 'mga' }],
  widgets: [{ id: 'w1', type: 'valor', typeVersion: 1, placement: { x: 0, y: 0, w: 400, h: 200 }, data: { dataset: 'vendas.total' } }],
} as unknown as Dashboard;

const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
const recusa = (code: string) => json(401, { code, status: 401, title: 'Acesso encerrado', detail: `detalhe ${code}` }, 'application/problem+json');

function servidor(dados: () => Response = () => json(200, { fields: [{ field: 'v' }], rows: [{ v: 42 }], meta: { cached: false, truncated: false, generatedAt: 'x' } }),
                  release: () => Response = () => json(200, { id: 'r9', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: telao })) {
  const chamadas: { url: string; auth: string | null; corpo?: Record<string, unknown> }[] = [];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    chamadas.push({ url: u, auth: new Headers(init?.headers).get('Authorization'), corpo: init?.body ? JSON.parse(String(init.body)) : undefined });
    if (u.endsWith('/display/release')) return release();
    if (u.endsWith('/display/data')) return dados();
    return json(500, {});
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (ui: React.ReactNode, fetch: typeof globalThis.fetch) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" widgets={[valor]} fetch={fetch}>{ui}</ArchBoardProvider>
  </MantineProvider>,
);
const esperar = (ms = 40) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });

afterEach(() => { history.replaceState(null, '', '/'); sessionStorage.clear(); vi.useRealTimers(); });

describe('DashboardDisplay', () => {
  it('lê o token do fragmento #t=', () => {
    expect(tokenFromHash('#t=abc_-1')).toBe('abc_-1');
    expect(tokenFromHash('#x=1&t=zz')).toBe('zz');
    expect(tokenFromHash('')).toBeUndefined();
    expect(tokenFromHash('#t=')).toBeUndefined();
  });

  // Cenário: Token fora do servidor de logs.
  it('o token vai só no cabeçalho Authorization: Display, nunca na URL', async () => {
    history.replaceState(null, '', '/telao#t=segredo123');
    const s = servidor();
    montar(<DashboardDisplay />, s.fetch);
    await esperar();
    expect(screen.getByTestId('display-stage')).toBeTruthy();
    expect(screen.getByTestId('valor').textContent).toBe('42');
    expect(s.chamadas.map((c) => c.url)).toEqual(['/api/display/release', '/api/display/data']);
    expect(s.chamadas.every((c) => c.auth === 'Display segredo123' && !c.url.includes('segredo123'))).toBe(true);
    // ADR-024, item 2: o token sai da barra de endereço e fica só na sessão da aba, para a recarga.
    expect(location.hash).toBe('');
    expect(location.pathname).toBe('/telao');
    expect(sessionStorage.getItem('archboard.display-token')).toBe('segredo123');
    // Sem barra de filtros (quiosque).
    expect(screen.queryByTestId('viewer-filters')).toBeNull();
    expect(document.querySelector('[data-screen="display"]')!.getAttribute('data-state')).toBe('ready');
  });

  // Cenário: Token revogado — a próxima chamada de dados é recusada e a tela mostra o aviso.
  it('link revogado na chamada de dados troca a tela pelo aviso de acesso encerrado', async () => {
    const encerrado = vi.fn();
    const s = servidor(() => recusa('display.link.revoked'));
    montar(<DashboardDisplay token="tk" onAccessEnded={encerrado} />, s.fetch);
    await esperar();
    const aviso = screen.getByTestId('display-ended');
    expect(aviso.textContent).toContain('Acesso encerrado');
    expect(aviso.textContent).toContain('detalhe display.link.revoked');
    expect(screen.queryByTestId('display-stage')).toBeNull();
    expect(encerrado).toHaveBeenCalledWith('display.link.revoked');
  });

  // Cenário: Link vencido.
  it('link vencido já na publicação mostra o aviso, sem tentar de novo', async () => {
    const s = servidor(undefined, () => recusa('display.link.expired'));
    montar(<DashboardDisplay token="tk" />, s.fetch);
    await esperar();
    expect(screen.getByTestId('display-ended').textContent).toContain('detalhe display.link.expired');
    expect(screen.queryByRole('button')).toBeNull();
    expect(s.chamadas).toHaveLength(1);
  });

  it('sem token não chama o servidor e explica', async () => {
    const s = servidor();
    montar(<DashboardDisplay />, s.fetch);
    await esperar();
    expect(screen.getByTestId('display-ended').textContent).toContain('link de exibição completo');
    expect(s.chamadas).toHaveLength(0);
  });

  it('outro erro (rede) permite tentar de novo', async () => {
    let falha = true;
    const s = servidor(undefined, () => {
      if (falha) { falha = false; throw new TypeError('rede'); }
      return json(200, { id: 'r9', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: telao });
    });
    montar(<DashboardDisplay token="tk" />, s.fetch);
    await esperar();
    fireEvent.click(screen.getByRole('button'));
    await esperar();
    expect(screen.getByTestId('display-stage')).toBeTruthy();
  });

  // Cenário: Cursor parado no telão.
  it('cursor parado por 3 s some e volta ao mover o mouse', async () => {
    const s = servidor();
    montar(<DashboardDisplay token="tk" />, s.fetch);
    await esperar();
    const painel = () => screen.getByTestId('display-stage').parentElement as HTMLElement;
    expect(painel().style.cursor).toBe('');
    await esperar(CURSOR_PARADO_MS + 50);
    expect(painel().style.cursor).toBe('none');
    act(() => { window.dispatchEvent(new Event('pointermove')); });
    expect(painel().style.cursor).toBe('');
  });

  it('recarga sem fragmento usa o token guardado na sessão da aba', async () => {
    sessionStorage.setItem('archboard.display-token', 'guardado');
    const s = servidor();
    montar(<DashboardDisplay />, s.fetch);
    await esperar();
    expect(s.chamadas[0]!.auth).toBe('Display guardado');
  });

  // ADR-024, adendo: o canal de tempo real do telão usa o link; revogado no canal, a tela também se encerra.
  it('tempo real pelo link: canal em /display/streams; link revogado no canal encerra a tela', async () => {
    const urls: string[] = [];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      const u = String(url);
      urls.push(`${u} ${new Headers(init?.headers).get('Authorization')}`);
      if (u.endsWith('/display/release')) {
        return json(200, { id: 'r9', dashboardId: 'd', number: 1, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: telao });
      }
      if (u.endsWith('/display/data')) {
        return json(400, { code: 'dataset.stream.wrong-type', status: 400, detail: 'tempo real' }, 'application/problem+json');
      }
      return recusa('display.link.revoked');
    }) as typeof globalThis.fetch;
    montar(<DashboardDisplay token="tk" />, fetch);
    await esperar(80);
    expect(urls).toContain('/api/display/streams/vendas.total?widgetId=w1 Display tk');
    expect(screen.getByTestId('display-ended').textContent).toContain('detalhe display.link.revoked');
  });
});
