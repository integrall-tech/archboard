import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import type { Dashboard } from '../modelo';
import { DashboardList, newGridDashboard } from './ListaDePaineis';

const esperar = (ms = 30) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });

function servidor(settings: Record<string, unknown> = {}) {
  const chamadas: { metodo: string; url: string; corpo?: unknown }[] = [];
  let lista = [
    { id: 'd1', name: 'Vendas do mês', updatedAt: '2026-11-28T17:42:00Z', updatedBy: 'marina', activeReleaseId: 'r3', activeReleaseNumber: 3, layoutMode: 'grid',
      targets: [{ slot: 'home.gestor', role: 'GESTOR', userId: null }] },
    { id: 'd2', name: 'Carteira do vendedor', updatedAt: '2026-11-26T15:20:00Z', updatedBy: 'otavio', activeReleaseId: null, layoutMode: 'grid', targets: [] },
  ];
  const json = (s: number, b?: unknown) => new Response(b === undefined ? null : JSON.stringify(b), { status: s, headers: { 'Content-Type': 'application/json' } });
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, corpo });
    if (u.endsWith('/settings/effective')) return json(200, { 'layout.modes-enabled': ['grid', 'canvas'], 'layout.grid.columns': 12, ...settings });
    if (u.endsWith('/dashboards') && metodo === 'GET') return json(200, lista);
    if (u.endsWith('/dashboards') && metodo === 'POST') return json(201, { id: 'novo', name: (corpo as Dashboard).name, revision: 'r1', document: corpo });
    if (u.endsWith('/duplicate')) return json(201, { id: 'copia', name: (corpo as { name: string }).name, revision: 'r1', document: {} });
    if (metodo === 'DELETE') { lista = lista.filter((d) => !u.endsWith(`/${d.id}`)); return json(204); }
    return json(404, { code: 'resource.not-found' });
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

function montar(fetch: typeof globalThis.fetch, onOpen = vi.fn()) {
  render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" fetch={fetch} locale="pt-BR"><DashboardList onOpen={onOpen} /></ArchBoardProvider>
    </MantineProvider>,
  );
  return onOpen;
}

describe('lista de painéis', () => {
  it('mostra modo, estado, destino e autor, do mais recente; a busca filtra', async () => {
    montar(servidor().fetch);
    await esperar();
    const tabela = screen.getByTestId('dashboards-table');
    const linhas = tabela.querySelectorAll('[data-dashboard]');
    expect([...linhas].map((l) => l.getAttribute('data-dashboard'))).toEqual(['d1', 'd2']);
    expect(linhas[0]!.textContent).toContain('Grade');
    // Cenário: Painel publicado.
    expect(linhas[0]!.textContent).toContain('Publicado · v3');
    expect(linhas[0]!.textContent).toContain('home.gestor · GESTOR · qualquer');
    expect(linhas[1]!.textContent).toContain('Rascunho');
    fireEvent.change(screen.getByLabelText('Buscar por nome ou autor'), { target: { value: 'otavio' } });
    expect([...tabela.querySelectorAll('[data-dashboard]')].map((l) => l.getAttribute('data-dashboard'))).toEqual(['d2']);
    fireEvent.change(screen.getByLabelText('Buscar por nome ou autor'), { target: { value: 'zzz' } });
    expect(tabela.textContent).toContain('Nenhum painel encontrado.');
  });

  it('novo painel: só modos editáveis, grade do tenant, e abre o criado', async () => {
    const s = servidor();
    const onOpen = montar(s.fetch);
    await esperar();
    fireEvent.click(screen.getByTestId('new-dashboard'));
    const dialogo = await screen.findByTestId('new-dialog');
    expect((within(dialogo).getByLabelText(/Canvas livre/) as HTMLInputElement).disabled).toBe(false);
    expect((within(dialogo).getByLabelText(/Grade responsiva/) as HTMLInputElement).checked).toBe(true);
    fireEvent.change(within(dialogo).getByLabelText('Nome'), { target: { value: 'Metas da equipe' } });
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Criar' }));
    await esperar();
    const post = s.chamadas.find((c) => c.metodo === 'POST')!.corpo as Dashboard;
    expect(post).toEqual({ schemaVersion: 1, name: 'Metas da equipe', layout: { mode: 'grid', columns: 12, rowHeight: 16, gap: 8 }, widgets: [] });
    expect(onOpen).toHaveBeenCalledWith('novo');
  });

  it('duplicar abre a cópia; excluir pede confirmação e recarrega', async () => {
    const s = servidor();
    const onOpen = montar(s.fetch);
    await esperar();
    fireEvent.click(screen.getByRole('button', { name: 'Ações de Vendas do mês' }));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Duplicar' }));
    await esperar();
    expect(s.chamadas.find((c) => c.url.endsWith('/d1/duplicate'))!.corpo).toEqual({ name: 'Vendas do mês (cópia)' });
    expect(onOpen).toHaveBeenCalledWith('copia');

    fireEvent.click(screen.getByRole('button', { name: 'Ações de Carteira do vendedor' }));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Excluir' }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir de vez' }));
    await esperar();
    expect(s.chamadas.some((c) => c.metodo === 'DELETE' && c.url.endsWith('/dashboards/d2'))).toBe(true);
    expect([...screen.getByTestId('dashboards-table').querySelectorAll('[data-dashboard]')].map((l) => l.getAttribute('data-dashboard'))).toEqual(['d1']);
  });

  it('documento novo usa as quebras do tenant quando vêm como mapa', () => {
    expect(newGridDashboard('x', { 'layout.grid.breakpoints': { lg: 1280, md: 996, sm: 768, xs: 480 } }).layout.breakpoints).toEqual({ lg: 1280, md: 996, sm: 768, xs: 480 });
  });

  // Cenário: Telão 4K.
  it('novo painel em canvas com a predefinição de tela: esquema escuro e paleta display', async () => {
    const s = servidor({ 'layout.canvas.presets': ['1920x1080', '3840x2160'] });
    const onOpen = montar(s.fetch);
    await esperar();
    fireEvent.click(screen.getByTestId('new-dashboard'));
    const dialogo = await screen.findByTestId('new-dialog');
    fireEvent.click(within(dialogo).getByLabelText(/Canvas livre/));
    const tamanho = within(dialogo).getByLabelText('Tamanho da tela', { selector: 'input' }) as HTMLInputElement;
    fireEvent.click(tamanho);
    const lista = await waitFor(() => document.getElementById(tamanho.getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: '3840 × 2160', hidden: true }));
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Criar' }));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'POST')!.corpo).toMatchObject({
      layout: { mode: 'canvas', width: 3840, height: 2160, fit: 'contain' }, theme: { scheme: 'dark', palette: 'display' }, widgets: [],
    });
    expect(onOpen).toHaveBeenCalledWith('novo');
  });

  it('"Agendar envio" só em painel publicado e com a agenda disponível no tenant', async () => {
    montar(servidor().fetch);
    await esperar();
    expect(screen.queryByTestId('open-schedules')).toBeNull();
  });

  it('com a agenda disponível, "Agendar envio" abre a gaveta do painel publicado', async () => {
    const s = servidor({ 'schedule.enabled': true });
    montar(s.fetch);
    await esperar();
    const botoes = screen.getAllByTestId('open-schedules');
    expect(botoes).toHaveLength(1);
    expect(botoes[0]!.closest('[data-dashboard]')!.getAttribute('data-dashboard')).toBe('d1');
    fireEvent.click(botoes[0]!);
    await esperar();
    expect(screen.getByText('Envios agendados · Vendas do mês')).toBeTruthy();
    expect(s.chamadas.some((c) => c.url === '/api/schedules?dashboardId=d1')).toBe(true);
  });
});
