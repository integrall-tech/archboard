import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { TemplateGallery } from './GaleriaDeTemplates';

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

const LISTA = [
  { id: 'product:gestor', source: 'product', name: 'Visão do gestor comercial', category: 'Vendas', mode: 'grid', widgetCount: 8,
    datasets: ['vendas.total'], missingDatasets: [], thumbnail: true },
  { id: 't1', source: 'tenant', name: 'Diretoria semanal', category: null, mode: 'canvas', widgetCount: 10,
    datasets: ['vendas.total', 'clientes.cobertura'], missingDatasets: ['clientes.cobertura'], thumbnail: false },
];

function montar(onOpen = vi.fn()) {
  const pedidos: string[] = [];
  const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    pedidos.push(`${init?.method ?? 'GET'} ${u}`);
    if (u.endsWith('/thumbnail')) return new Response(new Uint8Array([0x89, 0x50]), { status: 200 });
    if (u.endsWith('/apply')) {
      return json({ dashboard: { id: 'd9', name: 'Diretoria semanal' }, presentDatasets: ['vendas.total'], missingDatasets: ['clientes.cobertura'] }, 201);
    }
    if (init?.method === 'DELETE') return new Response(null, { status: 204 });
    return json(LISTA);
  }) as typeof globalThis.fetch;
  render(<MantineProvider><ArchBoardProvider baseUrl="/api" locale="pt-BR" fetch={fetch}><TemplateGallery onOpen={onOpen} /></ArchBoardProvider></MantineProvider>);
  return pedidos;
}

describe('galeria de templates (contrato de telas, templates)', () => {
  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:miniatura');
    URL.revokeObjectURL = vi.fn();
  });

  it('cartões com modo, widgets, datasets ausentes e miniatura só de quem tem', async () => {
    const pedidos = montar();
    await espera();
    expect(document.querySelector('[data-screen="templates"]')!.getAttribute('data-state')).toBe('ready');
    const cards = within(screen.getByTestId('template-cards')).getAllByTestId('template-card');
    expect(cards).toHaveLength(2);
    expect(cards[0]!.textContent).toContain('Grade · 8 widgets');
    expect(cards[0]!.textContent).toContain('Todos os datasets presentes');
    expect(cards[0]!.textContent).toContain('Do produto');
    expect(cards[1]!.textContent).toContain('1 dataset(s) ausente(s)');
    expect(pedidos.filter((p) => p.endsWith('/thumbnail'))).toEqual(['GET /api/templates/product%3Agestor/thumbnail']);
    // Template do produto não tem excluir.
    expect(within(cards[0]!).queryByRole('button', { name: /Excluir/ })).toBeNull();
  });

  // Cenário "Template com dataset ausente": o relatório nomeia presentes e ausentes antes de abrir.
  it('aplicar mostra o relatório e abre o painel criado', async () => {
    const onOpen = vi.fn();
    montar(onOpen);
    await espera();
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar o template Diretoria semanal' }));
    await espera();
    const relatorio = screen.getByTestId('template-report');
    expect(within(relatorio).getByTestId('template-present').textContent).toBe('vendas.total');
    expect(within(relatorio).getByTestId('template-missing').textContent).toBe('clientes.cobertura');
    fireEvent.click(screen.getByTestId('template-open'));
    expect(onOpen).toHaveBeenCalledWith('d9');
  });

  it('excluir template do tenant pede confirmação', async () => {
    const pedidos = montar();
    await espera();
    fireEvent.click(screen.getByRole('button', { name: 'Excluir o template Diretoria semanal' }));
    await espera();
    fireEvent.click(screen.getAllByRole('button', { name: 'Excluir' }).at(-1)!);
    await espera();
    expect(pedidos).toContain('DELETE /api/templates/t1');
  });
});
