import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { SalvarComoTemplate } from './SalvarComoTemplate';

vi.mock('../exportar/exportar', () => ({ thumbnailPng: vi.fn(async () => 'iVBORw0KGgo=') }));

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };

describe('salvar como template (B.3)', () => {
  it('grava o rascunho antes, gera a miniatura e envia nome, categoria e miniatura', async () => {
    const corpos: unknown[] = [];
    const fetch = (async (_url: RequestInfo | URL, init?: RequestInit) => {
      corpos.push(JSON.parse(String(init?.body)));
      return new Response('{"id":"t1","source":"tenant","name":"Metas"}', { status: 201, headers: { 'Content-Type': 'application/json' } });
    }) as typeof globalThis.fetch;
    const before = vi.fn(async () => {});
    const alvo = { current: document.createElement('div') };
    render(<MantineProvider><ArchBoardProvider baseUrl="/api" locale="pt-BR" fetch={fetch}>
      <SalvarComoTemplate opened onClose={() => {}} dashboardId="d1" name="Metas do mês" target={alvo} background="#fff" before={before} />
    </ArchBoardProvider></MantineProvider>);
    await espera();
    fireEvent.change(screen.getByLabelText('Nome do template'), { target: { value: 'Metas' } });
    fireEvent.change(screen.getByLabelText('Categoria (opcional)'), { target: { value: 'Vendas' } });
    fireEvent.click(screen.getByTestId('save-template-confirm'));
    await espera();
    expect(before).toHaveBeenCalled();
    expect(corpos).toEqual([{ dashboardId: 'd1', name: 'Metas', category: 'Vendas', thumbnail: 'iVBORw0KGgo=' }]);
    expect(screen.getByRole('status').textContent).toBe('Template Metas salvo.');
  });
});
