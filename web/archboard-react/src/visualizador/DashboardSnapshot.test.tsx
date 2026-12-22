// Tarefa 7.1 (ADR-031, item 5): página de desenho, com o tíquete só no cabeçalho Authorization: Render e a marca de
// pronto só depois de todos os widgets.
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardSnapshot, SNAPSHOT_ERROR_ATTRIBUTE, SNAPSHOT_READY_ATTRIBUTE, situacaoDosWidgets, ticketFromHash } from './DashboardSnapshot';
import { definicao } from '../../test/apoio';
import type { Dashboard } from '../modelo';

const valor = definicao('valor', ({ data }) => <span data-testid="valor">{data.rows?.map((r) => String(r.v)).join(',')}</span>);

const widget = (id: string, x: number) => ({ id, type: 'valor', typeVersion: 1, placement: { x: x * 100, y: 0, w: 400, h: 200 },
  data: { dataset: `ds.${id}` } });
const painel: Dashboard = {
  schemaVersion: 1, name: 'Devoluções',
  layout: { mode: 'canvas', width: 1920, height: 1080, fit: 'contain' },
  widgets: [widget('w1', 0), widget('w2', 6), widget('w3', 12)],
} as unknown as Dashboard;

const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
const linhas = (v: number) => json(200, { fields: [{ field: 'v' }], rows: [{ v }], meta: { cached: false, truncated: false, generatedAt: 'x' } });

/** Dados de cada widget com atraso próprio; `falha` responde erro para aquele widget. */
function servidor(atrasos: Record<string, number>, falha?: string) {
  const chamadas: { url: string; auth: string | null }[] = [];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    chamadas.push({ url: u, auth: new Headers(init?.headers).get('Authorization') });
    if (u.endsWith('/display/release')) {
      return json(200, { id: 'r9', dashboardId: 'd', number: 3, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: painel });
    }
    if (u.endsWith('/display/data')) {
      const id = String(JSON.parse(String(init?.body)).widgetId);
      await new Promise((r) => setTimeout(r, atrasos[id] ?? 0));
      if (id === falha) return json(400, { code: 'data.param.invalid-option', status: 400, title: 'Opção inválida' }, 'application/problem+json');
      return linhas(Number(id.slice(1)));
    }
    return json(404, {});
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (ui: React.ReactNode, fetch: typeof globalThis.fetch) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" widgets={[valor]} fetch={fetch}>{ui}</ArchBoardProvider>
  </MantineProvider>,
);
const esperar = (ms = 40) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
/** Espera a página marcar pronto ou erro, até 3 s. */
async function ateMarcar() {
  for (let i = 0; i < 150 && !document.documentElement.hasAttribute(SNAPSHOT_READY_ATTRIBUTE); i++) await esperar(20);
}
const marca = () => document.documentElement.getAttribute(SNAPSHOT_READY_ATTRIBUTE);
const codigo = () => document.documentElement.getAttribute(SNAPSHOT_ERROR_ATTRIBUTE);

afterEach(() => {
  history.replaceState(null, '', '/');
  document.documentElement.removeAttribute(SNAPSHOT_READY_ATTRIBUTE);
  document.documentElement.removeAttribute(SNAPSHOT_ERROR_ATTRIBUTE);
});

describe('situacaoDosWidgets', () => {
  it('painel com widgets e palco ainda vazio continua carregando', () => {
    const palco = document.createElement('div');
    expect(situacaoDosWidgets(palco, 2).status).toBe('loading');
    expect(situacaoDosWidgets(palco, 0).status).toBe('done');
  });
});

describe('DashboardSnapshot', () => {
  it('lê o tíquete do fragmento #ticket=', () => {
    expect(ticketFromHash('#ticket=abc_-1')).toBe('abc_-1');
    expect(ticketFromHash('#v=1&ticket=zz')).toBe('zz');
    expect(ticketFromHash('#t=x')).toBeUndefined();
  });

  // Cenário (viewer): Pronto depois dos dados.
  it('só marca pronto depois que os três widgets mostram os dados, com Authorization: Render', async () => {
    history.replaceState(null, '', '/snapshot#ticket=tq-1');
    const s = servidor({ w1: 10, w2: 120, w3: 250 });
    montar(<DashboardSnapshot />, s.fetch);
    // Enquanto algum widget carrega, nada de marca.
    for (let i = 0; i < 40 && screen.queryAllByTestId('valor').filter((e) => e.textContent).length < 3; i++) {
      expect(marca()).toBeNull();
      await esperar(20);
    }
    await ateMarcar();
    expect(screen.getAllByTestId('valor').map((e) => e.textContent)).toEqual(['1', '2', '3']);
    expect(marca()).toBe('ready');
    expect(codigo()).toBeNull();
    expect(screen.getByTestId('snapshot-stage')).toBeTruthy();
    expect(screen.queryByTestId('viewer-filters')).toBeNull();
    expect(s.chamadas.every((c) => c.auth === 'Render tq-1' && !c.url.includes('tq-1'))).toBe(true);
    expect(s.chamadas[0]?.url).toBe('/api/display/release');
  });

  // Cenário (viewer): Widget com erro.
  it('widget com erro deixa a página pronta com o código do erro', async () => {
    const s = servidor({ w1: 10, w2: 30, w3: 10 }, 'w2');
    montar(<DashboardSnapshot ticket="tq-2" />, s.fetch);
    await ateMarcar();
    expect(marca()).toBe('error');
    expect(codigo()).toBe('data.param.invalid-option');
  });

  it('sem tíquete ou com o tíquete recusado, marca erro sem abrir o painel', async () => {
    montar(<DashboardSnapshot />, servidor({}).fetch);
    await esperar();
    expect(marca()).toBe('error');
    expect(codigo()).toBe('render.ticket.missing');

    document.documentElement.removeAttribute(SNAPSHOT_READY_ATTRIBUTE);
    const recusa = vi.fn(async () => json(401, { code: 'scope.unauthenticated', status: 401, title: 'x' }, 'application/problem+json'));
    montar(<DashboardSnapshot ticket="vencido" />, recusa as unknown as typeof globalThis.fetch);
    await esperar();
    expect(marca()).toBe('error');
    expect(codigo()).toBe('scope.unauthenticated');
  });
});
