import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { SecaoDePacotes } from './Pacotes';

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' } });

const RELATORIO = {
  formatVersion: 1, editorVersion: '0.7.0', exportedAt: '2026-12-04T10:00:00Z',
  dashboards: [{ id: 'p-novo', name: 'Cobertura de clientes', schemaVersion: 1, status: 'new', existingName: null },
    { id: 'p-vendas', name: 'Vendas do mês', schemaVersion: 1, status: 'conflict', existingName: 'Vendas do mês' }],
  datasets: [{ key: 'erp.vendas', status: 'create', connection: 'erp', connectionMissing: true }],
  missingDatasets: ['clientes.cobertura'],
  assets: [{ id: 'logo', mediaType: 'image/png', size: 10, status: 'renamed' }],
  migrations: 0,
};

function montar(respostas: (url: string, init?: RequestInit) => Response) {
  const pedidos: { url: string; method: string; body: unknown }[] = [];
  const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
    pedidos.push({ url: String(url), method: init?.method ?? 'GET', body: init?.body });
    return respostas(String(url), init);
  }) as typeof globalThis.fetch;
  render(<MantineProvider><ArchBoardProvider baseUrl="/api" locale="pt-BR" fetch={fetch}><SecaoDePacotes /></ArchBoardProvider></MantineProvider>);
  return pedidos;
}

describe('pacotes na tela templates (C.5)', () => {
  // Cenário "Conflito de painel": o relatório marca o conflito e o usuário escolhe.
  it('analisa, mostra o relatório, envia o mesmo arquivo com as escolhas e mostra o resultado', async () => {
    const pedidos = montar((url) => (url.includes('/analyze') ? json(RELATORIO)
      : json({ created: ['p-novo'], replaced: ['p-vendas'], copies: {}, skipped: [], datasetsCreated: ['erp.vendas'], assetsCreated: ['x'], renamedAssets: { logo: 'x' } })));
    const arquivo = new File([new Uint8Array([0x50, 0x4b])], 'paineis-homologacao.zip', { type: 'application/zip' });
    fireEvent.change(document.querySelector('input[type="file"]')!, { target: { files: [arquivo] } });
    await espera();
    const r = screen.getByTestId('import-report');
    expect(r.textContent).toContain('paineis-homologacao.zip');
    expect(within(r).getByTestId('import-dashboards').textContent).toContain('Conflito com "Vendas do mês"');
    expect(within(r).getByTestId('import-datasets').textContent).toContain('erp.vendas: será criado Falta a conexão erp.');
    expect(within(r).getByTestId('import-missing').textContent).toBe('clientes.cobertura');
    expect(within(r).getByTestId('import-migrations').textContent).toBe('0 migração(ões) de formato');
    // Padrão do conflito: criar cópia; troca para substituir.
    const escolha = screen.getByTestId('import-choice-p-vendas') as HTMLInputElement;
    expect(escolha.value).toBe('Criar cópia');
    fireEvent.click(escolha);
    const lista = await waitFor(() => document.getElementById(escolha.getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: 'Substituir', hidden: true }));
    fireEvent.click(screen.getByTestId('import-confirm'));
    await espera();
    const envio = pedidos.find((p) => p.url.includes('/packages/import'))!;
    expect(envio.url).toBe('/api/packages/import?choice=p-vendas%3Areplace');
    expect(envio.body).toBe(arquivo);
    expect(screen.getByTestId('import-result').textContent).toContain('1 painel(éis) criado(s), 1 substituído(s)');
  });

  it('recusa da análise (caminho fora da raiz) aparece como alerta, sem relatório', async () => {
    montar(() => json({ code: 'package.path.invalid', title: 'Caminho', detail: 'A entrada ../x está fora das pastas do pacote.' }, 400));
    fireEvent.change(document.querySelector('input[type="file"]')!, { target: { files: [new File(['x'], 'ruim.zip')] } });
    await espera();
    expect(screen.queryByTestId('import-report')).toBeNull();
    expect(screen.getByRole('alert').textContent).toBe('A entrada ../x está fora das pastas do pacote.');
  });

  it('exportar marca painéis e baixa o ZIP com o nome do servidor', async () => {
    URL.createObjectURL = vi.fn(() => 'blob:pacote');
    URL.revokeObjectURL = vi.fn();
    const clique = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    const pedidos = montar((url) => (url.endsWith('/dashboards')
      ? json([{ id: 'p1', name: 'Vendas do mês' }, { id: 'p2', name: 'Telão' }])
      : new Response(new Uint8Array([0x50, 0x4b]), { status: 200, headers: { 'Content-Disposition': 'attachment; filename="archboard-paineis-2026-12-04.zip"' } })));
    fireEvent.click(screen.getByTestId('open-export'));
    await espera();
    fireEvent.click(screen.getByLabelText('Telão'));
    fireEvent.click(screen.getByTestId('export-confirm'));
    await espera();
    const envio = pedidos.find((p) => p.url.endsWith('/packages/export'))!;
    expect(JSON.parse(String(envio.body))).toEqual({ dashboardIds: ['p2'] });
    expect(clique).toHaveBeenCalled();
    clique.mockRestore();
  });
});
