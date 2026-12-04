import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../../provider/ArchBoardProvider';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import { SeletorDeArquivo } from '../../editor/formulario/SeletorDeArquivo';
import { TEMA } from '../../../test/apoio';
import type { DashboardWidget } from '../../modelo';

const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' } });

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };

function comFetch(ui: React.ReactNode, fetch: typeof globalThis.fetch) {
  return (
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" locale="pt-BR" widgets={builtinWidgets} fetch={fetch}>{ui}</ArchBoardProvider>
    </MantineProvider>
  );
}

const w = (props: Record<string, unknown>): DashboardWidget => ({ id: 'img', type: 'image', typeVersion: 1, placement: {}, props });

describe('widget image (RFC-003, seção 4.1)', () => {
  const criadas: string[] = [];
  const revogadas: string[] = [];
  beforeEach(() => {
    criadas.length = 0; revogadas.length = 0;
    URL.createObjectURL = vi.fn(() => { const u = `blob:teste/${criadas.length + 1}`; criadas.push(u); return u; });
    URL.revokeObjectURL = vi.fn((u: string) => { revogadas.push(u); });
  });
  afterEach(() => vi.restoreAllMocks());

  it('lê o arquivo pela API, mostra pela URL blob com o texto alternativo e a libera ao sair', async () => {
    const pedidos: string[] = [];
    const fetch = (async (url: RequestInfo | URL) => {
      pedidos.push(String(url));
      return new Response(PNG, { status: 200, headers: { 'Content-Type': 'image/png' } });
    }) as typeof globalThis.fetch;
    const { unmount } = render(comFetch(<WidgetFrame widget={w({ asset: 'a1', alt: 'Logotipo', fit: 'cover' })} data={{ status: 'none' }} theme={TEMA} />, fetch));
    await espera();
    const img = screen.getByRole('img', { name: 'Logotipo' });
    expect(img.getAttribute('src')).toBe('blob:teste/1');
    expect((img as HTMLImageElement).style.objectFit).toBe('cover');
    expect(pedidos).toEqual(['/api/assets/a1']);
    unmount();
    expect(revogadas).toEqual(['blob:teste/1']);
  });

  it('sem arquivo, mensagem; arquivo que não carrega, alerta; nenhum pedido a URL externa', async () => {
    const pedidos: string[] = [];
    const fetch = (async (url: RequestInfo | URL) => {
      pedidos.push(String(url));
      return json({ code: 'not-found', title: 'Não encontrado' }, 404);
    }) as typeof globalThis.fetch;
    render(comFetch(<>
      <WidgetFrame widget={w({})} data={{ status: 'none' }} theme={TEMA} />
      <WidgetFrame widget={{ ...w({ asset: 'https://exemplo.com/x.png' }), id: 'img2' }} data={{ status: 'none' }} theme={TEMA} />
    </>, fetch));
    await espera();
    expect(screen.getByText('Nenhuma imagem escolhida')).toBeTruthy();
    expect(screen.getByRole('alert').textContent).toBe('Não foi possível carregar a imagem');
    // Um valor com cara de URL vira só um id na rota do repositório.
    expect(pedidos).toEqual([`/api/assets/${encodeURIComponent('https://exemplo.com/x.png')}`]);
  });
});

describe('seletor de arquivo do editor', () => {
  it('lista só imagens, envia o arquivo pelo corpo e escolhe o enviado', async () => {
    const pedidos: { url: string; method: string; type: string | null; body: unknown }[] = [];
    let lista = [{ id: 'f1', name: 'fonte.woff2', mediaType: 'font/woff2', size: 1, sha256: 'x', createdAt: '2026-12-04T10:00:00Z' }];
    const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), method: init?.method ?? 'GET', type: new Headers(init?.headers).get('Content-Type'), body: init?.body });
      if (init?.method === 'POST') {
        const novo = { id: 'a2', name: 'logo.png', mediaType: 'image/png', size: 8, sha256: 'y', createdAt: '2026-12-04T11:00:00Z' };
        lista = [novo, ...lista];
        return json(novo, 201);
      }
      return json(lista);
    }) as typeof globalThis.fetch;
    const onChange = vi.fn();
    render(comFetch(<SeletorDeArquivo value={undefined} onChange={onChange} field={{ path: 'asset', label: 'x', kind: 'custom', editor: 'asset' }}
      widget={{ type: 'image', props: {} }} />, fetch));
    await espera();
    const arquivo = new File([PNG], 'logo.png', { type: 'image/png' });
    const input = document.querySelector('input[type="file"]') as HTMLInputElement;
    expect(input.accept).toBe('image/png,image/jpeg,image/webp');
    fireEvent.change(input, { target: { files: [arquivo] } });
    await espera();
    await espera();
    const envio = pedidos.find((p) => p.method === 'POST')!;
    expect(envio.url).toBe('/api/assets?name=logo.png');
    expect(envio.type).toBe('application/octet-stream');
    expect(envio.body).toBe(arquivo);
    expect(onChange).toHaveBeenCalledWith('a2');
  });

  it('recusa do servidor (SVG) aparece como alerta', async () => {
    const fetch = (async (_url: RequestInfo | URL, init?: RequestInit) => (init?.method === 'POST'
      ? json({ code: 'asset.type.not-allowed', title: 'Tipo', detail: 'SVG não é aceito.' }, 415)
      : json([]))) as typeof globalThis.fetch;
    const onChange = vi.fn();
    render(comFetch(<SeletorDeArquivo value={undefined} onChange={onChange} field={{ path: 'asset', label: 'x', kind: 'custom', editor: 'asset' }}
      widget={{ type: 'image', props: {} }} />, fetch));
    await espera();
    fireEvent.change(document.querySelector('input[type="file"]')!, { target: { files: [new File(['<svg/>'], 'logo.png')] } });
    await espera();
    expect(screen.getByRole('alert').textContent).toBe('SVG não é aceito.');
    expect(onChange).not.toHaveBeenCalled();
  });
});
