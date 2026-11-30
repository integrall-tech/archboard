import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { builtinWidgets } from '../registro/catalogo';
import { DashboardEditor } from './DashboardEditor';
import type { Dashboard } from '../modelo';

const documento = (): Dashboard => ({
  schemaVersion: 1, name: 'Vendas do mês', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8 },
  widgets: [
    { id: 'w1', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, props: { title: 'Faturamento' },
      data: { dataset: 'vendas.total', mapping: { value: 'total' } } },
    { id: 'w2', type: 'rich-text', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } }, props: { content: 'Avisos' } },
  ],
});

interface Opcoes { conflito?: boolean; tipos?: string[] }

function servidor({ conflito = false, tipos }: Opcoes = {}) {
  const chamadas: { metodo: string; url: string; headers: Record<string, string>; corpo?: unknown }[] = [];
  let revisao = 1;
  let atual = documento();
  const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, headers: (init?.headers ?? {}) as Record<string, string>, corpo });
    if (u.endsWith('/settings/effective')) {
      return json(200, { 'editor.autosave': '30ms', 'editor.undo-steps': 100, 'assistant.enabled': true, 'widgets.enabled-types': tipos ?? ['*'] });
    }
    if (u.endsWith('/dashboards/d1') && metodo === 'GET') {
      return json(200, { id: 'd1', name: atual.name, revision: `r${revisao}`, document: atual, activeReleaseId: null });
    }
    if (u.endsWith('/dashboards/d1') && metodo === 'PUT') {
      if (conflito) return json(409, { code: 'dashboard.conflict', status: 409, detail: 'Painel alterado.' }, 'application/problem+json');
      atual = corpo as Dashboard;
      revisao++;
      return json(200, { id: 'd1', name: atual.name, revision: `r${revisao}`, document: atual });
    }
    if (u.endsWith('/data')) return json(200, { fields: [{ field: 'total', unit: 'BRL' }], rows: [{ total: 10 }], meta: { cached: false, truncated: false, generatedAt: 'x' } });
    return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json');
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas, mudarNoServidor: (nome: string) => { atual = { ...atual, name: nome }; revisao++; } };
}

const montar = (fetch: typeof globalThis.fetch) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" widgets={builtinWidgets} fetch={fetch}><DashboardEditor dashboardId="d1" /></ArchBoardProvider>
  </MantineProvider>,
);
const esperar = (ms = 60) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
const renomear = async (nome: string) => {
  fireEvent.click(screen.getByTestId('dashboard-name'));
  const input = screen.getByLabelText('Nome do painel');
  fireEvent.change(input, { target: { value: nome } });
  fireEvent.keyDown(input, { key: 'Enter' });
  await act(async () => {});
};

describe('DashboardEditor', () => {
  it('tem as regiões do contrato de telas (designer-grid)', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    const tela = document.querySelector('[data-screen="designer-grid"]')!;
    expect(tela.getAttribute('data-state')).toBe('ready');
    for (const id of ['designer-header', 'dashboard-name', 'undo', 'left-panel', 'canvas-grid', 'right-panel', 'designer-footer',
      'open-publish', 'open-assistant', 'widget-w1', 'widget-w2']) {
      expect(screen.getByTestId(id), id).toBeTruthy();
    }
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas do mês');
    expect(screen.getByTestId('designer-footer').textContent).toContain('Grade de 24 colunas');
    expect(screen.getByTestId('designer-footer').textContent).toContain('2 widgets');
    // Prévia de dados do rascunho: pelo id do painel, não de publicação.
    const dados = s.chamadas.find((c) => c.url.endsWith('/data'));
    expect(dados?.corpo).toMatchObject({ dashboardId: 'd1', widgetId: 'w1', dataset: 'vendas.total' });
  });

  it('renomear é um comando: desfazer pelo botão e por Ctrl+Z, refazer por Ctrl+Shift+Z', async () => {
    montar(servidor().fetch);
    await esperar();
    expect((screen.getByTestId('undo') as HTMLButtonElement).disabled).toBe(true);
    await renomear('Vendas de novembro');
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas de novembro');
    fireEvent.keyDown(window, { key: 'z', ctrlKey: true });
    await act(async () => {});
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas do mês');
    fireEvent.keyDown(window, { key: 'z', ctrlKey: true, shiftKey: true });
    await act(async () => {});
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas de novembro');
    fireEvent.click(screen.getByTestId('undo'));
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas do mês');
  });

  it('salva automaticamente com If-Match e passa a usar a revisão nova', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    await renomear('Primeira');
    await esperar();
    await renomear('Segunda');
    await esperar();
    const puts = s.chamadas.filter((c) => c.metodo === 'PUT');
    expect(puts.map((p) => p.headers['If-Match'])).toEqual(['"r1"', '"r2"']);
    expect((puts[1]!.corpo as Dashboard).name).toBe('Segunda');
    expect(screen.getByTestId('save-status').dataset.status).toBe('saved');
  });

  // Cenário: Duas abas.
  it('conflito avisa, mantém a alteração e recarrega a versão atual quando pedido', async () => {
    const s = servidor({ conflito: true });
    montar(s.fetch);
    await esperar();
    await renomear('Minha versão');
    await esperar();
    expect(screen.getByTestId('save-status').dataset.status).toBe('conflict');
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Minha versão');
    s.mudarNoServidor('Versão da outra aba');
    fireEvent.click(screen.getByRole('button', { name: 'Recarregar a versão atual' }));
    await esperar();
    expect(screen.getByTestId('dashboard-name').textContent).toBe('Versão da outra aba');
    expect(screen.getByTestId('save-status').dataset.status).toBe('saved');
    expect((screen.getByTestId('undo') as HTMLButtonElement).disabled).toBe(true);
  });

  it('seleção pela lista de camadas e pela grade; Esc limpa; ? mostra os atalhos', async () => {
    montar(servidor().fetch);
    await esperar();
    fireEvent.click(screen.getByRole('tab', { name: 'Camadas' }));
    fireEvent.click(within(screen.getByTestId('layers')).getByRole('option', { name: /Faturamento/ }));
    expect(screen.getByTestId('right-panel').textContent).toContain('w1');
    fireEvent.click(screen.getByTestId('widget-w2'));
    expect(document.querySelector('[data-cell="w2"]')!.getAttribute('data-selected')).toBe('true');
    fireEvent.click(screen.getByTestId('widget-w1'), { shiftKey: true });
    expect(screen.getByTestId('right-panel').textContent).toContain('2 widgets selecionados');
    fireEvent.keyDown(window, { key: 'Escape' });
    await act(async () => {});
    expect(screen.getByTestId('right-panel').textContent).toContain('Selecione um widget para configurar.');

    fireEvent.keyDown(window, { key: '?' });
    await waitFor(() => expect(screen.getByTestId('shortcuts-help').textContent).toContain('Desfazer'));
  });

  it('tema do painel pelo cabeçalho é desfazível', async () => {
    montar(servidor().fetch);
    await esperar();
    const tela = () => document.querySelector('[data-screen="designer-grid"]')!.getAttribute('data-scheme');
    expect(tela()).toBe('light');
    fireEvent.click(screen.getByText('Escuro'));
    expect(tela()).toBe('dark');
    fireEvent.click(screen.getByTestId('undo'));
    expect(tela()).toBe('light');
  });

  describe('biblioteca de componentes', () => {
    it('por categoria, com busca; clique cria o widget no fim, selecionado, e desfazer remove', async () => {
      montar(servidor().fetch);
      await esperar();
      const lib = screen.getByTestId('widget-library');
      expect(within(lib).getByRole('group', { name: 'Indicadores' })).toBeTruthy();
      expect(within(lib).getByRole('group', { name: 'Estrutura' })).toBeTruthy();
      fireEvent.change(within(lib).getByRole('searchbox'), { target: { value: 'medidor' } });
      expect(within(lib).queryByTestId('library-kpi-card')).toBeNull();
      fireEvent.click(within(lib).getByRole('button', { name: 'Medidor' }));
      await act(async () => {});
      expect(screen.getByTestId('widget-gauge-1')).toBeTruthy();
      expect(screen.getByTestId('right-panel').textContent).toContain('gauge-1');
      expect(screen.getByTestId('designer-footer').textContent).toContain('3 widgets');
      fireEvent.click(screen.getByTestId('undo'));
      expect(screen.queryByTestId('widget-gauge-1')).toBeNull();
    });

    // Cenário: Tipos liberados.
    it('mostra só os tipos liberados pelo tenant', async () => {
      montar(servidor({ tipos: ['kpi-card', 'line'] }).fetch);
      await esperar();
      const itens = within(screen.getByTestId('widget-library')).getAllByRole('button').map((b) => b.getAttribute('data-testid'));
      expect(itens).toEqual(['library-kpi-card', 'library-line']);
    });
  });
});
