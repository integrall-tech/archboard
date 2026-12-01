// Tarefa 5.4 (ADR-024, item 6): criar, listar e revogar links de exibição; token mostrado uma vez.
import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { escopoEmTexto, LinksDeExibicao, valorDoAtributo } from './LinksDeExibicao';
import type { DisplayLinkInfo } from '../api/tipos';

const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });

function servidor() {
  const links: DisplayLinkInfo[] = [];
  const pedidos: { metodo: string; url: string; corpo?: Record<string, unknown> }[] = [];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    pedidos.push({ metodo, url: u, corpo });
    const base = '/api/dashboards/d1/releases/r1/display-links';
    if (u === base && metodo === 'GET') return json(200, links);
    if (u === base && metodo === 'POST') {
      if (corpo.validityDays > 90) {
        return json(400, { code: 'display.link.validity', status: 400, detail: 'A validade do link precisa ser de 1 a 90 dias.', max: 90 }, 'application/problem+json');
      }
      const novo: DisplayLinkInfo = { id: `l${links.length + 1}`, dashboardId: 'd1', releaseId: 'r1', name: corpo.name, attributes: corpo.attributes,
        expiresAt: '2026-12-31T12:00:00Z', createdAt: '2026-12-01T12:00:00Z', createdBy: 'ana', status: 'ACTIVE' };
      links.unshift(novo);
      return json(201, { ...novo, token: 'TOKEN-SECRETO' });
    }
    const revogar = new RegExp(`^${base}/(\\w+)$`).exec(u);
    if (revogar && metodo === 'DELETE') {
      const l = links.find((x) => x.id === revogar[1])!;
      l.status = 'REVOKED';
      return new Response(null, { status: 204 });
    }
    return json(404, {});
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, pedidos, links };
}

const montar = (fetch: typeof globalThis.fetch, displayUrl?: (t: string) => string) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" fetch={fetch}>
      <LinksDeExibicao opened onClose={() => {}} dashboardId="d1" release={{ id: 'r1', number: 3 }} displayUrl={displayUrl} />
    </ArchBoardProvider>
  </MantineProvider>,
);
const esperar = () => act(async () => { await new Promise((r) => setTimeout(r, 30)); });

describe('links de exibição no editor', () => {
  it('valor do atributo no tipo provável e escopo em texto', () => {
    expect(valorDoAtributo(' 42 ')).toBe(42);
    expect(valorDoAtributo('true')).toBe(true);
    expect(valorDoAtributo('mga')).toBe('mga');
    expect(escopoEmTexto({ vendedorId: 42, filiais: ['mga', 'ldb'] })).toBe('vendedorId = 42 · filiais = mga, ldb');
  });

  // Cenário: Token mostrado uma vez.
  it('cria com escopo vendedorId = 42 e 30 dias; o link completo só aparece na resposta, e a lista não tem o token', async () => {
    const s = servidor();
    montar(s.fetch, (t) => `https://exemplo.com/telao#t=${t}`);
    await esperar();
    expect(screen.getByText('Nenhum link de exibição.')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Nome'), { target: { value: 'TV da sala' } });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar atributo' }));
    fireEvent.change(screen.getByLabelText('Atributo'), { target: { value: 'vendedorId' } });
    fireEvent.change(screen.getByLabelText('Valor'), { target: { value: '42' } });
    fireEvent.click(screen.getByTestId('create-display-link'));
    await esperar();

    expect(s.pedidos.find((p) => p.metodo === 'POST')!.corpo).toEqual({ name: 'TV da sala', validityDays: 30, attributes: { vendedorId: 42 } });
    expect((screen.getByTestId('display-link-url') as HTMLInputElement).value).toBe('https://exemplo.com/telao#t=TOKEN-SECRETO');
    const linha = document.querySelector('[data-display-link="l1"]') as HTMLElement;
    expect(linha.textContent).toContain('TV da sala');
    expect(linha.textContent).toContain('vendedorId = 42');
    expect(linha.textContent).toContain('Ativo');
    expect(linha.textContent).toContain('Válido até');
    expect(linha.textContent).not.toContain('TOKEN-SECRETO');
  });

  it('sem displayUrl, mostra só o fragmento #t=', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    fireEvent.change(screen.getByLabelText('Nome'), { target: { value: 'TV' } });
    fireEvent.click(screen.getByTestId('create-display-link'));
    await esperar();
    expect((screen.getByTestId('display-link-url') as HTMLInputElement).value).toBe('#t=TOKEN-SECRETO');
  });

  it('validade acima do teto do tenant mostra a mensagem do servidor', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    fireEvent.change(screen.getByLabelText('Nome'), { target: { value: 'TV' } });
    fireEvent.change(screen.getByLabelText('Validade (dias)'), { target: { value: '120' } });
    fireEvent.click(screen.getByTestId('create-display-link'));
    await esperar();
    expect(screen.getByRole('alert').textContent).toContain('1 a 90 dias');
    expect(screen.queryByTestId('display-link-created')).toBeNull();
  });

  it('revogar pede confirmação e a lista passa a mostrar Revogado', async () => {
    const s = servidor();
    s.links.push({ id: 'l9', dashboardId: 'd1', releaseId: 'r1', name: 'TV antiga', attributes: {}, expiresAt: '2026-12-31T12:00:00Z',
      createdAt: '2026-11-01T12:00:00Z', createdBy: 'ana', lastUsedAt: '2026-11-30T08:00:00Z', status: 'ACTIVE' });
    montar(s.fetch);
    await esperar();
    const linha = () => document.querySelector('[data-display-link="l9"]') as HTMLElement;
    expect(linha().textContent).toContain('tenant inteiro');
    fireEvent.click(within(linha()).getByRole('button', { name: 'Revogar o link TV antiga' }));
    fireEvent.click(within(linha()).getByRole('button', { name: 'Encerrar o acesso agora' }));
    await esperar();
    expect(s.pedidos.some((p) => p.metodo === 'DELETE' && p.url.endsWith('/display-links/l9'))).toBe(true);
    expect(linha().getAttribute('data-status')).toBe('REVOKED');
    expect(within(linha()).queryByRole('button')).toBeNull();
  });
});
