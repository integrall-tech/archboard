import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DatasetCatalog } from './CatalogoDeDatasets';

const esperar = (ms = 30) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
/**
 * A tela pronta: a tabela só aparece depois de carregar os datasets e as conexões. Esperar por ela, e não por um
 * tempo fixo, evita falhar quando a máquina está ocupada (por exemplo, com o Chromium dos E2E rodando junto).
 */
const pronto = () => screen.findByTestId('datasets-table', undefined, { timeout: 5000 });

const porDia = {
  key: 'vendas.por-dia', name: 'Faturamento por dia', type: 'sql', origin: 'TENANT', tenantRule: 'required', byAttribute: true, attribute: 'vendedorId',
  params: [{ name: 'periodo', type: 'dateRange', required: true }], output: [{ field: 'dia', type: 'date', role: 'time' }, { field: 'valor', type: 'number', role: 'measure', unit: 'BRL' }],
  document: { key: 'vendas.por-dia', name: 'Faturamento por dia', type: 'sql', connection: 'erp', scope: { tenant: 'required', user: 'by-attribute', attribute: 'vendedorId' },
    params: [{ name: 'periodo', type: 'dateRange', required: true }], definition: { sql: 'select 1' }, output: [{ field: 'dia', type: 'date', role: 'time' }, { field: 'valor', type: 'number', role: 'measure', unit: 'BRL' }],
    cache: { ttlSeconds: 300 }, limits: { maxRows: 500, timeoutSeconds: 10 } },
};
const metas = { key: 'metas.equipe', name: 'Metas', type: 'static', origin: 'PLATFORM', tenantRule: 'global', byAttribute: false, attribute: null, params: [], output: [{ field: 'meta', role: 'measure' }],
  document: { key: 'metas.equipe', name: 'Metas', type: 'static', scope: { tenant: 'global' }, definition: { rows: [] } } };

interface Opcoes { gestor?: boolean; recusar?: { status: number; body: unknown } }

function servidor({ gestor = true, recusar }: Opcoes = {}) {
  const chamadas: { metodo: string; url: string; corpo?: unknown }[] = [];
  const json = (s: number, b?: unknown, t = 'application/json') => new Response(b === undefined ? null : JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
  const conexoes = [{ key: 'erp', kind: 'jdbc', url: 'jdbc:postgresql://db/erp', username: 'leitor', secretName: null, hasSecret: true, dialect: 'POSTGRESQL', updatedAt: '2026-11-20T10:00:00Z', updatedBy: 'ana' },
    { key: 'erp.api', kind: 'http', url: 'https://api.aurora.com.br/v1', username: null, secretName: 'Authorization', hasSecret: true, dialect: null, updatedAt: '2026-11-20T10:00:00Z', updatedBy: 'ana' },
    { key: 'fabrica', kind: 'mqtt', url: 'ssl://broker.aurora.com.br:8883', username: 'painel', secretName: null, hasSecret: true, dialect: null, updatedAt: '2026-11-20T10:00:00Z', updatedBy: 'ana' }];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, corpo });
    if (u.endsWith('/datasets') && metodo === 'GET') {
      return json(200, gestor ? [porDia, metas] : [{ ...porDia, document: null }, { ...metas, document: null }]);
    }
    if (u.endsWith('/connections') && metodo === 'GET') {
      return gestor ? json(200, conexoes) : json(403, { code: 'permission.denied', status: 403 }, 'application/problem+json');
    }
    if (metodo === 'PUT' && recusar) return json(recusar.status, recusar.body, 'application/problem+json');
    if (u.includes('/datasets/') && metodo === 'PUT') return json(200, { ...porDia, ...(corpo as object), document: corpo });
    if (u.includes('/connections/') && metodo === 'PUT') return json(200, { ...conexoes[0], ...(corpo as object), secret: undefined });
    if (metodo === 'POST' || metodo === 'DELETE') return json(204);
    return json(404, { code: 'resource.not-found' }, 'application/problem+json');
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

function montar(fetch: typeof globalThis.fetch) {
  render(<MantineProvider><ArchBoardProvider baseUrl="/api" fetch={fetch} locale="pt-BR"><DatasetCatalog /></ArchBoardProvider></MantineProvider>);
}

describe('catálogo de datasets', () => {
  it('lista com tipo, escopo e cache; o detalhe mostra parâmetros, saída e limites', async () => {
    montar(servidor().fetch);
    await pronto();
    const tabela = screen.getByTestId('datasets-table');
    expect([...tabela.querySelectorAll('[data-dataset]')].map((l) => l.getAttribute('data-dataset'))).toEqual(['metas.equipe', 'vendas.por-dia']);
    expect(tabela.querySelector('[data-dataset="vendas.por-dia"]')!.textContent).toContain('Por tenant · por vendedorId');
    expect(tabela.querySelector('[data-dataset="vendas.por-dia"]')!.textContent).toContain('300 s');
    fireEvent.click(within(tabela).getByRole('button', { name: 'vendas.por-dia' }));
    const detalhe = screen.getByTestId('dataset-detail');
    expect(detalhe.textContent).toContain('periodo: dateRange *');
    expect(detalhe.textContent).toContain('valor · number · measure · BRL');
    expect(detalhe.textContent).toContain('500 linhas · 10 s');
    expect(detalhe.textContent).toContain('erp');
  });

  it('dataset da plataforma não se edita no tenant', async () => {
    montar(servidor().fetch);
    await pronto();
    fireEvent.click(within(screen.getByTestId('datasets-table')).getByRole('button', { name: 'metas.equipe' }));
    expect(within(screen.getByTestId('dataset-detail')).queryByRole('button', { name: 'Editar' })).toBeNull();
  });

  it('sem gerir datasets: sem conexões, sem novo e sem editar', async () => {
    montar(servidor({ gestor: false }).fetch);
    await pronto();
    expect(screen.queryByRole('tab', { name: 'Conexões' })).toBeNull();
    expect(screen.queryByTestId('new-dataset')).toBeNull();
    expect(within(screen.getByTestId('dataset-detail')).queryByRole('button', { name: 'Editar' })).toBeNull();
  });

  it('novo dataset SQL: monta o documento da RFC-002 e grava', async () => {
    const s = servidor();
    montar(s.fetch);
    await pronto();
    fireEvent.click(screen.getByTestId('new-dataset'));
    const form = screen.getByTestId('dataset-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'vendas.ranking' } });
    fireEvent.change(within(form).getByLabelText(/^Nome/), { target: { value: 'Ranking' } });
    const conexao = within(form).getByLabelText(/^Conexão/, { selector: 'input' }) as HTMLInputElement;
    fireEvent.click(conexao);
    const lista = await waitFor(() => document.getElementById(conexao.getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: 'erp · POSTGRESQL', hidden: true }));
    fireEvent.change(within(form).getByLabelText(/^SQL/), { target: { value: 'select vendedor, sum(total) as total from v where data between :periodo.inicio and :periodo.fim group by 1' } });
    fireEvent.click(within(form).getByRole('button', { name: 'Adicionar parâmetro' }));
    fireEvent.change(within(form).getByLabelText('Nome do parâmetro 1'), { target: { value: 'periodo' } });
    fireEvent.click(within(form).getByLabelText('Obrigatório'));
    fireEvent.click(within(form).getByRole('button', { name: 'Adicionar campo' }));
    fireEvent.change(within(form).getByLabelText('Campo 1'), { target: { value: 'total' } });
    fireEvent.change(within(form).getByLabelText('Unidade do campo 1'), { target: { value: 'BRL' } });
    fireEvent.change(within(form).getByLabelText('Máximo de linhas'), { target: { value: '200' } });
    fireEvent.click(screen.getByTestId('save-dataset'));
    await esperar();
    const put = s.chamadas.find((c) => c.metodo === 'PUT')!;
    expect(put.url).toBe('/api/datasets/vendas.ranking');
    expect(put.corpo).toEqual({
      key: 'vendas.ranking', name: 'Ranking', type: 'sql', connection: 'erp',
      scope: { tenant: 'required', user: 'none' },
      params: [{ name: 'periodo', type: 'string', required: true }],
      output: [{ field: 'total', unit: 'BRL' }],
      definition: { sql: 'select vendedor, sum(total) as total from v where data between :periodo.inicio and :periodo.fim group by 1' },
      limits: { maxRows: 200 },
    });
    expect(screen.queryByTestId('dataset-form')).toBeNull();
  });

  /** Escolhe uma opção de um Select do Mantine pelo rótulo do campo. */
  const escolher = async (form: HTMLElement, rotulo: RegExp, opcao: string) => {
    const campo = within(form).getByLabelText(rotulo, { selector: 'input' }) as HTMLInputElement;
    fireEvent.click(campo);
    const lista = await waitFor(() => document.getElementById(campo.getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: opcao, hidden: true }));
  };

  // RFC-002, seção 3.1: o formulário monta a definição http; a conexão só entre as de API.
  it('novo dataset HTTP: método, caminho com variáveis, cabeçalhos, resultPath e campos', async () => {
    const s = servidor();
    montar(s.fetch);
    await pronto();
    fireEvent.click(screen.getByTestId('new-dataset'));
    const form = screen.getByTestId('dataset-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'erp.metas' } });
    fireEvent.change(within(form).getByLabelText(/^Nome/), { target: { value: 'Metas' } });
    await escolher(form, /^Tipo$/, 'API (HTTP)');
    const conexao = within(form).getByLabelText(/^Conexão/, { selector: 'input' }) as HTMLInputElement;
    fireEvent.click(conexao);
    const lista = await waitFor(() => document.getElementById(conexao.getAttribute('aria-controls') ?? '')!);
    expect(within(lista).queryByRole('option', { name: /^erp ·/, hidden: true })).toBeNull();
    fireEvent.click(within(lista).getByRole('option', { name: 'erp.api · https://api.aurora.com.br/v1', hidden: true }));
    fireEvent.change(within(form).getByLabelText(/^Caminho \*?$|^Caminho$/), { target: { value: '/metas?empresa={{tenantId}}' } });
    fireEvent.change(within(form).getByLabelText(/^Cabeçalhos/), { target: { value: '{"X-Usuario": "{{userId}}"}' } });
    fireEvent.change(within(form).getByLabelText(/^Caminho do resultado/), { target: { value: '$.data[*]' } });
    fireEvent.change(within(form).getByLabelText(/^Campos \(objeto/), { target: { value: '[1]' } });
    expect((screen.getByTestId('save-dataset') as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(within(form).getByLabelText(/^Campos \(objeto/), { target: { value: '{"equipe": "$.equipe", "meta": "$.valor"}' } });
    fireEvent.click(screen.getByTestId('save-dataset'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({
      key: 'erp.metas', name: 'Metas', type: 'http', connection: 'erp.api',
      scope: { tenant: 'required', user: 'none' }, params: [], output: [],
      definition: { method: 'GET', path: '/metas?empresa={{tenantId}}', headers: { 'X-Usuario': '{{userId}}' }, resultPath: '$.data[*]',
        fields: { equipe: '$.equipe', meta: '$.valor' } },
    });
  });

  // RFC-002, seção 3.2: stream MQTT com tópico, modo, janela e campo do tenant; sem parâmetros.
  it('novo dataset de tempo real: tópico, append com janela, campo do tenant e sem parâmetros', async () => {
    const s = servidor();
    montar(s.fetch);
    await pronto();
    fireEvent.click(screen.getByTestId('new-dataset'));
    const form = screen.getByTestId('dataset-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'pedidos.ao-vivo' } });
    fireEvent.change(within(form).getByLabelText(/^Nome/), { target: { value: 'Pedidos' } });
    await escolher(form, /^Tipo$/, 'Tempo real (WebSocket ou MQTT)');
    expect(within(form).queryByRole('button', { name: 'Adicionar parâmetro' })).toBeNull();
    await escolher(form, /^Conexão/, 'fabrica · mqtt');
    fireEvent.change(within(form).getByLabelText(/^Tópico/), { target: { value: 'aurora/pedidos/+' } });
    await escolher(form, /^Modo/, 'Acrescentar (série)');
    fireEvent.change(within(form).getByLabelText(/^Janela/), { target: { value: '30' } });
    expect((within(form).getByLabelText(/^Campo do tenant/) as HTMLInputElement).value).toBe('$.tenant');
    fireEvent.click(screen.getByTestId('save-dataset'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({
      key: 'pedidos.ao-vivo', name: 'Pedidos', type: 'stream', connection: 'fabrica',
      scope: { tenant: 'required', user: 'none' }, params: [], output: [],
      definition: { topic: 'aurora/pedidos/+', format: 'json', mode: 'append', window: 30, tenantField: '$.tenant' },
    });
  });

  it('violações do núcleo aparecem no formulário, que continua aberto', async () => {
    const s = servidor({ recusar: { status: 422, body: { code: 'dataset.invalid', status: 422, detail: 'A definição do dataset tem campos inválidos.',
      violations: [{ path: '$.definition.sql', code: 'dataset.sql.not-a-query' }] } } });
    montar(s.fetch);
    await pronto();
    fireEvent.click(within(screen.getByTestId('datasets-table')).getByRole('button', { name: 'vendas.por-dia' }));
    fireEvent.click(screen.getByTestId('edit-dataset'));
    const form = screen.getByTestId('dataset-form');
    expect((within(form).getByLabelText(/^Chave/) as HTMLInputElement).disabled).toBe(true);
    fireEvent.click(screen.getByTestId('save-dataset'));
    await esperar();
    const erro = within(form).getByTestId('save-error');
    expect(erro.textContent).toContain('A definição do dataset tem campos inválidos.');
    expect(erro.textContent).toContain('$.definition.sql · dataset.sql.not-a-query');
    // A edição preserva o que o formulário não mexe (escopo por atributo, cache, limites).
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toMatchObject({
      scope: { tenant: 'required', user: 'by-attribute', attribute: 'vendedorId' }, cache: { ttlSeconds: 300 }, limits: { maxRows: 500, timeoutSeconds: 10 },
    });
  });

  it('linhas fixas: JSON inválido bloqueia a gravação', async () => {
    montar(servidor().fetch);
    await pronto();
    fireEvent.click(screen.getByTestId('new-dataset'));
    const form = screen.getByTestId('dataset-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'x' } });
    fireEvent.change(within(form).getByLabelText(/^Nome/), { target: { value: 'X' } });
    const tipo = within(form).getByLabelText('Tipo', { selector: 'input' }) as HTMLInputElement;
    fireEvent.click(tipo);
    const lista = await waitFor(() => document.getElementById(tipo.getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: 'Linhas fixas (JSON)', hidden: true }));
    fireEvent.change(within(form).getByLabelText(/^Linhas/), { target: { value: '[{"a": 1}' } });
    expect(form.textContent).toContain('JSON inválido.');
    expect((screen.getByTestId('save-dataset') as HTMLButtonElement).disabled).toBe(true);
  });
});

describe('conexões', () => {
  const abrir = async (s: ReturnType<typeof servidor>) => {
    montar(s.fetch);
    await pronto();
    fireEvent.click(screen.getByRole('tab', { name: 'Conexões' }));
  };

  it('lista sem senha; editar com senha em branco mantém a gravada', async () => {
    const s = servidor();
    await abrir(s);
    const linha = screen.getByTestId('connections-table').querySelector('[data-connection="erp"]')!;
    expect(linha.textContent).toContain('jdbc:postgresql://db/erp');
    expect(linha.textContent).toContain('segredo gravado');
    fireEvent.click(screen.getByRole('button', { name: 'Editar a conexão erp' }));
    expect(screen.getByTestId('connection-form').textContent).toContain('Em branco mantém o segredo gravado.');
    fireEvent.click(screen.getByTestId('save-connection'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({ key: 'erp', kind: 'jdbc', url: 'jdbc:postgresql://db/erp', username: 'leitor' });
  });

  // Cenário: Conexão com privilégio de escrita — a recusa do núcleo chega com o privilégio encontrado.
  it('nova conexão: senha só no corpo; recusa por privilégio de escrita aparece', async () => {
    const s = servidor({ recusar: { status: 422, body: { code: 'connection.write-privilege', status: 422,
      detail: 'O usuário da conexão dw pode escrever no banco (INSERT em pedido). Use um usuário só de leitura.' } } });
    await abrir(s);
    fireEvent.click(screen.getByTestId('new-connection'));
    const form = screen.getByTestId('connection-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'dw' } });
    fireEvent.change(within(form).getByLabelText(/^URL JDBC/), { target: { value: 'jdbc:postgresql://dw/vendas' } });
    fireEvent.change(within(form).getByLabelText(/^Usuário/), { target: { value: 'etl' } });
    fireEvent.change(within(form).getByLabelText(/^Senha/), { target: { value: 's3gr3d0' } });
    fireEvent.click(screen.getByTestId('save-connection'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({ key: 'dw', kind: 'jdbc', url: 'jdbc:postgresql://dw/vendas', username: 'etl', secret: 's3gr3d0' });
    expect(within(form).getByTestId('save-error').textContent).toContain('INSERT em pedido');
  });

  it('senha na URL é recusada antes de enviar', async () => {
    await abrir(servidor());
    fireEvent.click(screen.getByTestId('new-connection'));
    const form = screen.getByTestId('connection-form');
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'dw' } });
    fireEvent.change(within(form).getByLabelText(/^URL JDBC/), { target: { value: 'jdbc:postgresql://dw/v?password=x' } });
    fireEvent.change(within(form).getByLabelText(/^Usuário/), { target: { value: 'etl' } });
    expect(form.textContent).toContain('O segredo vai no campo próprio, não na URL.');
    expect((screen.getByTestId('save-connection') as HTMLButtonElement).disabled).toBe(true);
  });

  // ADR-025: conexão de API com cabeçalho secreto; o valor só vai no corpo da gravação.
  it('conexão HTTP com cabeçalho secreto', async () => {
    const s = servidor();
    await abrir(s);
    fireEvent.click(screen.getByTestId('new-connection'));
    const form = screen.getByTestId('connection-form');
    fireEvent.click(within(form).getByText('API (HTTP)'));
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'erp.api' } });
    fireEvent.change(within(form).getByLabelText(/^URL base da API/), { target: { value: 'https://api.aurora.com.br/v1' } });
    expect((within(form).getByLabelText(/^Cabeçalho secreto/) as HTMLInputElement).value).toBe('Authorization');
    fireEvent.change(within(form).getByLabelText(/^Valor do cabeçalho/), { target: { value: 'Bearer abc' } });
    expect(form.textContent).toContain('hosts permitidos do tenant');
    fireEvent.click(screen.getByTestId('save-connection'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({ key: 'erp.api', kind: 'http',
      url: 'https://api.aurora.com.br/v1', secretName: 'Authorization', secret: 'Bearer abc' });
  });

  // add-design-assistant, 4.6: conexão llm com a chave do provedor do assistente (ADR-026, adendo).
  it('conexão llm: só a URL do provedor e a chave, que é obrigatória', async () => {
    const s = servidor();
    await abrir(s);
    fireEvent.click(screen.getByTestId('new-connection'));
    const form = screen.getByTestId('connection-form');
    fireEvent.click(within(form).getByText('Modelo de IA'));
    // A chave da conexão é campo de texto; a chave do provedor é de senha.
    fireEvent.change(within(form).getByRole('textbox', { name: /^Chave/ }), { target: { value: 'ia.openrouter' } });
    expect((within(form).getByLabelText(/^URL base da API do provedor/) as HTMLInputElement).value).toBe('https://openrouter.ai/api/v1');
    expect(within(form).queryByLabelText(/^Usuário/)).toBeNull();
    expect(within(form).queryByLabelText(/^Cabeçalho secreto/)).toBeNull();
    expect(form.textContent).toContain('Serve só ao assistente');
    expect((screen.getByTestId('save-connection') as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(within(form).getByLabelText(/^Chave do provedor/), { target: { value: 'sk-or-123' } });
    fireEvent.click(screen.getByTestId('save-connection'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({ key: 'ia.openrouter', kind: 'llm',
      url: 'https://openrouter.ai/api/v1', secret: 'sk-or-123' });
  });

  it('conexão MQTT: esquema do broker conferido; usuário opcional', async () => {
    const s = servidor();
    await abrir(s);
    fireEvent.click(screen.getByTestId('new-connection'));
    const form = screen.getByTestId('connection-form');
    fireEvent.click(within(form).getByText('MQTT'));
    fireEvent.change(within(form).getByLabelText(/^Chave/), { target: { value: 'fabrica' } });
    fireEvent.change(within(form).getByLabelText(/^Endereço do broker/), { target: { value: 'https://broker' } });
    expect((screen.getByTestId('save-connection') as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(within(form).getByLabelText(/^Endereço do broker/), { target: { value: 'ssl://broker.aurora.com.br:8883' } });
    fireEvent.click(screen.getByTestId('save-connection'));
    await esperar();
    expect(s.chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({ key: 'fabrica', kind: 'mqtt', url: 'ssl://broker.aurora.com.br:8883' });
  });
});
