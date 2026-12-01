import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';

const toPng = vi.fn(async (_node: HTMLElement, _options: unknown) => 'data:image/png;base64,AAAA');
vi.mock('html-to-image', () => ({ toPng: (node: HTMLElement, options: unknown) => toPng(node, options) }));

import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardViewer } from '../visualizador/DashboardViewer';
import { builtinWidgets } from '../registro/catalogo';
import type { Dashboard } from '../modelo';
import { EXPORT_IGNORE, exportFileName, includeInExport } from './exportar';

const esperar = () => act(async () => { await new Promise((r) => setTimeout(r, 40)); });

const painel: Dashboard = {
  schemaVersion: 1, name: 'Vendas do mês', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8 },
  widgets: [{ id: 't', type: 'rich-text', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 4 } }, props: { content: 'Avisos' } }],
} as Dashboard;

function servidor(viewer: Record<string, unknown> | 'erro') {
  const chamadas: string[] = [];
  const json = (s: number, b: unknown) => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': 'application/json' } });
  const fetch = vi.fn(async (url: RequestInfo | URL) => {
    const u = String(url);
    chamadas.push(u);
    if (u.endsWith('/settings/viewer')) return viewer === 'erro' ? json(403, { code: 'permission.denied', status: 403 }) : json(200, viewer);
    if (u.includes('/releases/')) return json(200, { id: 'r1', dashboardId: 'd', number: 2, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: painel });
    return json(404, { code: 'resource.not-found' });
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (fetch: typeof globalThis.fetch) => render(
  <MantineProvider><ArchBoardProvider baseUrl="/api" locale="pt-BR" widgets={builtinWidgets} fetch={fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider></MantineProvider>,
);

afterEach(() => toPng.mockClear());

describe('exportar como imagem', () => {
  it('nome do arquivo sem acento nem caminho, com a data', () => {
    expect(exportFileName('Vendas do mês / Filial', new Date(2026, 11, 1))).toBe('vendas-do-mes-filial-2026-12-01.png');
    expect(exportFileName('***', new Date(2026, 0, 9))).toBe('painel-2026-01-09.png');
  });

  it('fica de fora o que é da barra e as alças do editor', () => {
    const botao = document.createElement('span');
    botao.setAttribute(EXPORT_IGNORE, '');
    const alca = document.createElement('span');
    alca.className = 'react-resizable-handle';
    expect([includeInExport(botao), includeInExport(alca), includeInExport(document.createElement('div')), includeInExport(document.createTextNode('x'))])
      .toEqual([false, false, true, true]);
  });

  it('visualizador: com export.image.enabled ligado, gera o PNG do painel e baixa', async () => {
    const s = servidor({ 'export.image.enabled': true });
    montar(s.fetch);
    await esperar();
    const cliques: string[] = [];
    const original = HTMLAnchorElement.prototype.click;
    HTMLAnchorElement.prototype.click = function (this: HTMLAnchorElement) { cliques.push(this.download); };
    try {
      fireEvent.click(screen.getByTestId('export-image'));
      await esperar();
    } finally {
      HTMLAnchorElement.prototype.click = original;
    }
    expect(toPng).toHaveBeenCalledTimes(1);
    const [no, opcoes] = toPng.mock.calls[0]!;
    expect(no.querySelector('[data-testid="viewer-grid"]')).not.toBeNull();
    expect(opcoes).toMatchObject({ pixelRatio: 2 });
    expect(cliques).toHaveLength(1);
    expect(cliques[0]).toMatch(/^vendas-do-mes-\d{4}-\d{2}-\d{2}\.png$/);
  });

  // Cenário: Exportação desligada.
  it('visualizador: desligado ou sem resposta, a ação não aparece', async () => {
    montar(servidor({ 'export.image.enabled': false }).fetch);
    await esperar();
    expect(screen.getByTestId('viewer-grid')).toBeTruthy();
    expect(screen.queryByTestId('export-image')).toBeNull();
  });

  it('visualizador: sem os parâmetros do visualizador, a ação não aparece', async () => {
    const s = servidor('erro');
    montar(s.fetch);
    await esperar();
    expect(s.chamadas.some((u) => u.endsWith('/settings/viewer'))).toBe(true);
    expect(screen.queryByTestId('export-image')).toBeNull();
  });
});
