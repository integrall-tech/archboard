import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { builtinWidgets } from '../registro/catalogo';
import { DashboardEditor } from './DashboardEditor';
import type { Dashboard } from '../modelo';
import type { DatasetInfo } from '../api/tipos';
import type { FieldEditor } from '../contrato/widget';
import type { ArchBoardIcons } from '../icones/nomes';
import { DEFAULT_ICONS } from '../icones/nomes';
import { WIDGET_ICONS } from '../icones/widgets';
import { definicao } from '../../test/apoio';

const documento = (): Dashboard => ({
  schemaVersion: 1, name: 'Vendas do mês', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8 },
  variables: [{ key: 'filial', type: 'string', default: 'mga' }],
  filters: [{ id: 'f1', variable: 'filial', targets: [] }],
  widgets: [
    { id: 'w1', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, props: { title: 'Faturamento' },
      data: { dataset: 'vendas.total', params: { filial: '{{filial}}' }, mapping: { value: 'total' } } },
    { id: 'w2', type: 'rich-text', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } }, props: { content: 'Avisos' } },
  ],
});

interface Opcoes {
  /** Parâmetros efetivos a mais, por cima dos do teste. */
  parametros?: Record<string, unknown>;
  conflito?: boolean;
  /** A gravação do rascunho falha enquanto for verdadeiro. */
  falhaAoGravar?: () => boolean;
  tipos?: string[]; extras?: Dashboard['widgets'];
  ajuste?: (d: Dashboard) => Dashboard;
  /** Resposta do `TargetDirectory`; sem ela, o servidor responde vazio (hospedeiro sem diretório). */
  diretorio?: Record<string, { value: string; label: string }[]>;
  /** Violações que o núcleo devolve ao publicar. */
  violacoes?: unknown[];
  /** Quantas vezes o catálogo de datasets falha antes de responder. */
  falhasDatasets?: number;
  /** Datasets a mais no catálogo. */
  datasets?: DatasetInfo[];
}

function servidor({ conflito = false, falhaAoGravar = () => false, tipos, extras = [], ajuste = (d) => d, diretorio = {}, violacoes, parametros = {}, falhasDatasets = 0, datasets = [] }: Opcoes = {}) {
  let falhas = falhasDatasets;
  const atrasoPut = () => {};
  const chamadas: { metodo: string; url: string; headers: Record<string, string>; corpo?: unknown }[] = [];
  let revisao = 1;
  let atual = ajuste({ ...documento(), widgets: [...documento().widgets, ...extras] });
  const versoes: { id: string; number: number; label: string | null; createdAt: string; createdBy: string; document: Dashboard }[] = [
    { id: 'v1', number: 1, label: 'Inicial', createdAt: '2026-11-01T10:00:00Z', createdBy: 'ana', document: { ...atual, name: 'Vendas (v1)' } },
  ];
  const publicacoes: { id: string; number: number; datasets: string[]; targets: unknown[]; publishedAt: string; publishedBy: string }[] = [
    { id: 'r1', number: 1, datasets: ['vendas.total'], targets: [{ slot: 'home.vendedor', role: 'VENDEDOR', userId: null }], publishedAt: '2026-11-02T10:00:00Z', publishedBy: 'ana' },
  ];
  let ativa: string | null = 'r1';
  const rascunho = () => ({ id: 'd1', name: atual.name, revision: `r${revisao}`, document: atual, activeReleaseId: ativa });
  const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, headers: (init?.headers ?? {}) as Record<string, string>, corpo });
    if (u.endsWith('/settings/effective')) {
      return json(200, { 'editor.autosave': '30ms', 'editor.undo-steps': 100, 'assistant.enabled': true, 'widgets.enabled-types': tipos ?? ['*'], ...parametros });
    }
    if (u.endsWith('/dashboards/d1') && metodo === 'GET') {
      return json(200, rascunho());
    }
    if (u.endsWith('/dashboards/d1/versions') && metodo === 'GET') return json(200, versoes.map(({ document: _, ...v }) => v));
    if (u.endsWith('/dashboards/d1/versions') && metodo === 'POST') {
      const v = { id: `v${versoes.length + 1}`, number: versoes.length + 1, label: (corpo as { label?: string }).label ?? null, createdAt: '2026-11-30T10:00:00Z', createdBy: 'ana', document: atual };
      versoes.push(v);
      return json(201, v);
    }
    const restaurar = /\/dashboards\/d1\/versions\/(\d+)\/restore$/.exec(u);
    if (restaurar) {
      atual = versoes.find((v) => v.number === Number(restaurar[1]))!.document;
      revisao++;
      return json(200, rascunho());
    }
    if (u.endsWith('/dashboards/d1/releases') && metodo === 'GET') return json(200, publicacoes);
    if (u.endsWith('/dashboards/d1/releases') && metodo === 'POST') {
      if (violacoes) return json(422, { code: 'release.rejected', status: 422, detail: 'Publicação recusada.', violations: violacoes }, 'application/problem+json');
      const r = { id: `r${publicacoes.length + 1}`, number: publicacoes.length + 1, datasets: [], targets: (corpo as { targets: unknown[] }).targets, publishedAt: '2026-11-30T10:00:00Z', publishedBy: 'ana', document: atual };
      publicacoes.push(r);
      ativa = r.id;
      return json(201, r);
    }
    const reverter = /\/dashboards\/d1\/releases\/(\w+)\/revert$/.exec(u);
    if (reverter) { ativa = reverter[1]!; return json(200, rascunho()); }
    if (u.includes('/release-targets?')) {
      const q = new URL(u, 'http://x').searchParams;
      return json(200, (diretorio[q.get('kind')!] ?? []).filter((o) => o.value.includes(q.get('q') ?? '')));
    }
    if (u.endsWith('/dashboards/d1') && metodo === 'PUT') {
      atrasoPut();
      if (falhaAoGravar()) return json(503, { code: 'internal', status: 503 }, 'application/problem+json');
      if (conflito) return json(409, { code: 'dashboard.conflict', status: 409, detail: 'Painel alterado.' }, 'application/problem+json');
      atual = corpo as Dashboard;
      revisao++;
      return json(200, { id: 'd1', name: atual.name, revision: `r${revisao}`, document: atual });
    }
    if (u.endsWith('/datasets') && falhas > 0) { falhas--; return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json'); }
    if (u.endsWith('/datasets')) {
      return json(200, [
        { key: 'vendas.total', name: 'Totais de venda', type: 'sql', params: [{ name: 'periodo', type: 'dateRange', required: true }],
          output: [{ field: 'total', role: 'measure', unit: 'BRL' }, { field: 'pedidos', role: 'measure' }] },
        { key: 'vendas.por-dia', name: 'Faturamento por dia', type: 'sql', params: [{ name: 'filial', type: 'string', required: false },
          { name: 'dimensoes', type: 'stringList', required: false, options: [{ value: 'cidade', label: 'Cidade' }, { value: 'supervisor', label: 'Supervisor' }] },
          { name: 'somenteAtivos', type: 'boolean', required: false }],
          output: [{ field: 'dia', role: 'time' }, { field: 'valor', role: 'measure', unit: 'BRL' }] },
        ...datasets,
      ]);
    }
    if (u.endsWith('/data')) {
      if ((corpo as { dataset: string }).dataset === 'vendas.por-dia') {
        return json(200, { fields: [{ field: 'dia' }, { field: 'valor', unit: 'BRL' }], rows: [{ dia: '15', valor: 41200 }, { dia: '16', valor: 44850 }], meta: { cached: false, truncated: false, generatedAt: 'x' } });
      }
      return json(200, { fields: [{ field: 'total', unit: 'BRL' }], rows: [{ total: 10 }], meta: { cached: false, truncated: false, generatedAt: 'x' } });
    }
    return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json');
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas, mudarNoServidor: (nome: string) => { atual = { ...atual, name: nome }; revisao++; } };
}

const montar = (fetch: typeof globalThis.fetch, extra: { widgets?: typeof builtinWidgets; fieldEditors?: Record<string, FieldEditor>; icons?: ArchBoardIcons; variables?: Record<string, unknown>; onExit?: () => void } = {}) => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" widgets={extra.widgets ?? builtinWidgets} fieldEditors={extra.fieldEditors} icons={extra.icons} fetch={fetch}><DashboardEditor dashboardId="d1" variables={extra.variables} onExit={extra.onExit} /></ArchBoardProvider>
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

// Spec designer, "Fechar o editor sem perder alterações".
describe('sair do editor', () => {
  const gravados = (s: ReturnType<typeof servidor>) => s.chamadas.filter((c) => c.metodo === 'PUT').map((c) => (c.corpo as Dashboard).name);
  const lento = { parametros: { 'editor.autosave': '60s' } };

  it('grava e sai', async () => {
    const s = servidor(lento);
    const onExit = vi.fn();
    montar(s.fetch, { onExit });
    await esperar();
    await renomear('Novo');
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    await waitFor(() => expect(onExit).toHaveBeenCalledTimes(1));
    expect(gravados(s)).toEqual(['Novo']);
  });

  it('gravação falhou: continua aberto, com a alteração, e pergunta', async () => {
    let falha = true;
    const s = servidor({ ...lento, falhaAoGravar: () => falha });
    const onExit = vi.fn();
    montar(s.fetch, { onExit });
    await esperar();
    await renomear('Novo');
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar editando' }));
    await waitFor(() => expect(screen.queryByTestId('unsaved-exit')).toBeNull());
    expect(onExit).not.toHaveBeenCalled();
    expect(screen.getByTestId('dashboard-name').textContent).toContain('Novo');
    falha = false;
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    await waitFor(() => expect(onExit).toHaveBeenCalledTimes(1));
  });

  it('conflito: "Sair sem salvar" sai e não grava de novo', async () => {
    const s = servidor({ ...lento, conflito: true });
    const onExit = vi.fn();
    const { unmount } = montar(s.fetch, { onExit });
    await esperar();
    await renomear('Novo');
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    expect((await screen.findByTestId('unsaved-exit')).textContent).toContain('Outra pessoa alterou');
    fireEvent.click(screen.getByRole('button', { name: 'Sair sem salvar' }));
    expect(onExit).toHaveBeenCalledTimes(1);
    unmount();
    await esperar();
    expect(gravados(s)).toHaveLength(1);
  });

  it('hospedeiro desmonta o editor: a alteração pendente é gravada', async () => {
    const s = servidor(lento);
    const { unmount } = montar(s.fetch);
    await esperar();
    await renomear('Novo');
    unmount();
    await esperar();
    expect(gravados(s)).toEqual(['Novo']);
  });
});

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

  // Cenário: CD escolhido fora do painel.
  it('as variáveis do hospedeiro valem nos dados, acima do padrão, na edição e na pré-visualização, e não vão para o rascunho', async () => {
    const s = servidor();
    montar(s.fetch, { variables: { filial: 'ctba' } });
    await esperar();
    const dados = () => s.chamadas.filter((c) => c.url.endsWith('/data')).map((c) => (c.corpo as { params: unknown }).params);
    expect(dados()).toEqual([{ filial: 'ctba' }]);
    await renomear('Outro nome');
    await esperar(120);
    const gravado = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard;
    expect(gravado.variables).toEqual([{ key: 'filial', type: 'string', default: 'mga' }]);
    expect(JSON.stringify(gravado)).not.toContain('ctba');
    fireEvent.click(screen.getByRole('button', { name: 'Pré-visualizar' }));
    await screen.findByTestId('editor-preview');
    await esperar();
    expect(dados().length).toBeGreaterThan(1);
    expect(dados().every((p) => (p as { filial: string }).filial === 'ctba')).toBe(true);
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
    fireEvent.click(within(screen.getByTestId('layers')).getByRole('button', { name: /^Faturamento/ }));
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
    fireEvent.click(within(screen.getByTestId('designer-header')).getByText('Escuro'));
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

  describe('camadas, datasets e variáveis', () => {
    const abrir = async (aba: string) => { fireEvent.click(screen.getByRole('tab', { name: aba })); await act(async () => {}); };

    it('camadas: renomear, ocultar, bloquear e reordenar são desfazíveis', async () => {
      montar(servidor().fetch);
      await esperar();
      await abrir('Camadas');
      const camadas = () => [...screen.getByTestId('layers').querySelectorAll('[data-layer]')].map((e) => e.getAttribute('data-layer'));
      expect(camadas()).toEqual(['w1', 'w2']);

      fireEvent.click(screen.getByRole('button', { name: 'Renomear Faturamento' }));
      const nome = screen.getByLabelText('Nome da camada');
      fireEvent.change(nome, { target: { value: 'KPI principal' } });
      fireEvent.keyDown(nome, { key: 'Enter' });
      await act(async () => {});
      expect(screen.getByTestId('layers').textContent).toContain('KPI principal');

      fireEvent.click(screen.getByRole('button', { name: 'Descer KPI principal' }));
      expect(camadas()).toEqual(['w2', 'w1']);

      fireEvent.click(screen.getByRole('button', { name: 'Ocultar KPI principal' }));
      await esperar(20);
      expect(screen.queryByTestId('widget-w1')).toBeNull();
      expect(screen.getByRole('button', { name: 'Ocultar KPI principal' }).getAttribute('aria-pressed')).toBe('true');

      fireEvent.click(screen.getByRole('button', { name: 'Bloquear KPI principal' }));
      expect(screen.getByRole('button', { name: 'Bloquear KPI principal' }).getAttribute('aria-pressed')).toBe('true');

      for (let i = 0; i < 4; i++) fireEvent.click(screen.getByTestId('undo'));
      await esperar(20);
      expect(camadas()).toEqual(['w1', 'w2']);
      expect(screen.getByTestId('widget-w1')).toBeTruthy();
      expect(screen.getByTestId('layers').textContent).toContain('Faturamento');
    });

    it('datasets: catálogo com parâmetros e o contrato de saída', async () => {
      montar(servidor().fetch);
      await esperar();
      await abrir('Datasets');
      await esperar(20);
      const lista = screen.getByTestId('datasets-list');
      expect(lista.textContent).toContain('Totais de venda');
      fireEvent.click(within(lista).getByRole('button', { name: /Totais de venda/ }));
      await esperar(20);
      expect(lista.textContent).toContain('periodo · dateRange · obrigatório');
      expect(lista.textContent).toContain('total');
      expect(lista.textContent).toContain('medida');
      expect(lista.textContent).toContain('BRL');
      // Opções declaradas pela fonte (spec data-access, "Opções de parâmetro").
      fireEvent.click(within(lista).getByRole('button', { name: /Faturamento por dia/ }));
      await esperar(20);
      expect(lista.textContent).toContain('dimensoes · stringList · opções: Cidade, Supervisor');
    });

    it('variáveis: criar com validação da chave, editar o padrão e excluir junto com o filtro', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      await abrir('Variáveis');
      expect(screen.getByTestId('variables').textContent).toContain('usada por 1 widgets');

      fireEvent.click(screen.getByRole('button', { name: 'Nova variável' }));
      const form = await screen.findByTestId('variable-form');
      const chave = within(form).getByLabelText('Chave');
      fireEvent.change(chave, { target: { value: 'filial' } });
      expect(form.textContent).toContain('Já existe uma variável com essa chave.');
      fireEvent.change(chave, { target: { value: '1x' } });
      expect(form.textContent).toContain('Use letras, números e _');
      fireEvent.change(chave, { target: { value: 'vendedor' } });
      fireEvent.change(within(form).getByLabelText('Valor padrão'), { target: { value: 'Ana' } });
      fireEvent.click(within(form).getByRole('button', { name: 'Salvar' }));
      await act(async () => {});
      expect(screen.getByTestId('variables').textContent).toContain('vendedor');

      fireEvent.click(screen.getByRole('button', { name: 'Editar vendedor' }));
      const edita = await screen.findByTestId('variable-form');
      expect((within(edita).getByLabelText('Chave') as HTMLInputElement).disabled).toBe(true);
      fireEvent.change(within(edita).getByLabelText('Valor padrão'), { target: { value: 'Bruno' } });
      fireEvent.click(within(edita).getByRole('button', { name: 'Salvar' }));
      await act(async () => {});
      expect(screen.getByTestId('variables').textContent).toContain('Bruno');

      fireEvent.click(screen.getByRole('button', { name: 'Excluir filial' }));
      await esperar();
      const gravado = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard;
      expect(gravado.variables!.map((v) => v.key)).toEqual(['vendedor']);
      expect(gravado.variables![0]!.default).toBe('Bruno');
      expect(gravado.filters).toEqual([]);
      fireEvent.click(screen.getByTestId('undo'));
      expect(screen.getByTestId('variables').textContent).toContain('filial');
    }, 15_000);
  });

  describe('seleção: excluir, duplicar, copiar, colar e posição', () => {
    it('Delete exclui a seleção; Ctrl+D duplica e seleciona a cópia', async () => {
      montar(servidor().fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      fireEvent.keyDown(window, { key: 'd', ctrlKey: true });
      await act(async () => {});
      expect(screen.getByTestId('widget-kpi-card-1')).toBeTruthy();
      expect(screen.getByTestId('right-panel').textContent).toContain('kpi-card-1');
      fireEvent.keyDown(window, { key: 'Delete' });
      await act(async () => {});
      expect(screen.queryByTestId('widget-kpi-card-1')).toBeNull();
      fireEvent.click(screen.getByTestId('widget-w2'));
      fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
      await act(async () => {});
      expect(screen.queryByTestId('widget-w2')).toBeNull();
    });

    it('copiar põe os widgets na área de transferência; colar cria cópias com ids novos', async () => {
      montar(servidor().fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      const dados = new Map<string, string>();
      const area = { setData: (k: string, v: string) => dados.set(k, v), getData: (k: string) => dados.get(k) ?? '' };
      fireEvent.copy(window, { clipboardData: area });
      expect(JSON.parse(dados.get('application/x-archboard-widgets+json')!).widgets[0].id).toBe('w1');
      fireEvent.paste(window, { clipboardData: area });
      await act(async () => {});
      expect(screen.getByTestId('widget-kpi-card-1')).toBeTruthy();
      expect(screen.getByTestId('designer-footer').textContent).toContain('3 widgets');
    });

    it('posição: levar um widget para dentro de um contêiner e de volta ao painel', async () => {
      montar(servidor().fetch);
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Contêiner' }));
      await act(async () => {});
      fireEvent.click(screen.getByTestId('widget-w2'));
      const posicao = () => within(screen.getByTestId('right-panel')).getByLabelText('Posição', { selector: 'input' }) as HTMLInputElement;
      expect(posicao().value).toBe('Grade do painel');
      fireEvent.click(posicao());
      const lista = await waitFor(() => document.getElementById(posicao().getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: 'Contêiner', hidden: true }));
      await waitFor(() => expect(within(screen.getByTestId('children-container-1')).getByTestId('widget-w2')).toBeTruthy());
      fireEvent.click(screen.getByTestId('undo'));
      await esperar(30);
      // A grade do contêiner continua (vazia), para receber widgets; o w2 volta para a do painel.
      expect(within(screen.getByTestId('children-container-1')).queryByTestId('widget-w2')).toBeNull();
      expect(within(screen.getByTestId('editor-grid')).getByTestId('widget-w2')).toBeTruthy();
    }, 15_000);
  });

  describe('painel do widget: formulário, estilo e interação', () => {
    const ultimo = (s: ReturnType<typeof servidor>) => s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)?.corpo as Dashboard | undefined;

    it('campos do configSchema gravam nas props; texto grava ao sair; desfazer volta', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      const form = screen.getByTestId('widget-form');
      const titulo = within(form).getByLabelText('Título') as HTMLInputElement;
      expect(titulo.value).toBe('Faturamento');
      fireEvent.change(titulo, { target: { value: 'Receita' } });
      expect(screen.getByTestId('w1').textContent).toContain('Faturamento');
      fireEvent.blur(titulo);
      await act(async () => {});
      expect(screen.getByTestId('w1').textContent).toContain('Receita');
      fireEvent.click(within(form).getByLabelText('Alta é favorável'));
      await esperar();
      expect(ultimo(s)!.widgets[0]!.props).toMatchObject({ title: 'Receita', positiveIsGood: false });
      fireEvent.click(screen.getByTestId('undo'));
      fireEvent.click(screen.getByTestId('undo'));
      expect(screen.getByTestId('w1').textContent).toContain('Faturamento');
    });

    // add-flutter-renderer, tarefa 6.2: cenário "Aviso ao autor".
    it('widget sem versão nativa no app: o painel avisa o autor; com versão nativa, não', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      expect(screen.queryByTestId('widget-web-only')).toBeNull();
      fireEvent.click(screen.getByTestId('library-iframe'));
      await esperar();
      expect(screen.getByTestId('widget-web-only').textContent).toContain('não aparece no app');
    });

    it('estilo do cartão: espessura da borda e esconder o título', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      const form = screen.getByTestId('widget-form');
      fireEvent.change(within(form).getByLabelText('Espessura da borda (px)'), { target: { value: '3' } });
      fireEvent.click(within(form).getByLabelText('Mostrar o título'));
      await esperar();
      expect(ultimo(s)!.widgets[0]!.style).toEqual({ borderWidth: 3, showTitle: false });
      expect(screen.getByTestId('w1').textContent).not.toContain('Faturamento');
    });

    // Cenário: Clique filtra o painel (spec designer, "Filtro cruzado sem blueprint").
    it('interação: liga o select de um gráfico a uma variável', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Rosca' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Interação' }));
      const campo = screen.getByLabelText('Ao selecionar um item', { selector: 'input' }) as HTMLInputElement;
      expect(campo.value).toBe('Não faz nada');
      fireEvent.click(campo);
      const lista = await waitFor(() => document.getElementById(campo.getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: 'Gravar em variável: filial', hidden: true }));
      await esperar();
      const rosca = ultimo(s)!.widgets.find((w) => w.id === 'donut-1')!;
      expect(rosca.interactions).toEqual([{ event: 'select', variable: 'filial' }]);
      fireEvent.click(screen.getByTestId('widget-w1'));
      fireEvent.click(screen.getByRole('tab', { name: 'Interação' }));
      expect(screen.getByTestId('right-panel').textContent).toContain('Este widget não emite seleção de item.');
    }, 15_000);

    it('editor customizado do pacote (abas) e o registrado pelo hospedeiro', async () => {
      const meu = definicao('meu', () => <span>meu</span>, {
        configSchema: { tabs: [{ key: 'a', label: { 'pt-BR': 'Geral' }, fields: [{ path: 'cor', label: { 'pt-BR': 'Cor da marca' }, kind: 'custom', editor: 'marca' }] }] },
      });
      const Marca: FieldEditor = ({ value, onChange }) => (
        <button onClick={() => onChange('#ff0000')}>marca: {String(value ?? 'nenhuma')}</button>
      );
      const s = servidor();
      montar(s.fetch, { widgets: [...builtinWidgets, meu], fieldEditors: { marca: Marca } });
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Abas' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));
      await act(async () => {});
      expect((screen.getByLabelText('Chave 1') as HTMLInputElement).value).toBe('s1');

      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'meu' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('button', { name: 'marca: nenhuma' }));
      await esperar();
      expect(ultimo(s)!.widgets.find((w) => w.id === 'meu-1')!.props).toEqual({ cor: '#ff0000' });
      expect(ultimo(s)!.widgets.find((w) => w.id === 'tabs-1')!.props).toEqual({ tabs: [{ key: 's1', label: '1' }] });
    }, 15_000);
  });

  describe('aba Dados', () => {
    const escolher = async (rotulo: string, opcao: string) => {
      const campo = within(screen.getByTestId('widget-data')).getByLabelText(rotulo, { selector: 'input' }) as HTMLInputElement;
      fireEvent.click(campo);
      const lista = await waitFor(() => document.getElementById(campo.getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: opcao, hidden: true }));
      await act(async () => {});
    };

    // Cenários: Gráfico de linha; Prévia.
    it('linha: só datasets compatíveis; escolher liga os campos, e a prévia mostra as primeiras linhas', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Linha' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
      await esperar(20);
      const aba = screen.getByTestId('widget-data');
      expect(aba.textContent).toContain('1 de 2 compatíveis com este widget');
      await escolher('Dataset', 'Faturamento por dia · vendas.por-dia');
      expect((within(aba).getByLabelText('Categoria *', { selector: 'input' }) as HTMLInputElement).value).toBe('dia');

      fireEvent.click(within(aba).getByRole('button', { name: 'Prévia das primeiras linhas' }));
      await esperar();
      const previa = screen.getByTestId('data-preview');
      expect(previa.textContent).toContain('dia');
      expect(previa.textContent).toContain('41200');
      // A prévia grava o rascunho antes, e a chamada usa o id do painel.
      const put = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard;
      expect(put.widgets.find((w) => w.id === 'line-1')!.data).toEqual({ dataset: 'vendas.por-dia', params: { filial: '{{filial}}' }, mapping: { category: 'dia', value: 'valor' } });
      expect(s.chamadas.filter((c) => c.url.endsWith('/data')).at(-1)!.corpo).toMatchObject({ dashboardId: 'd1', widgetId: 'line-1', dataset: 'vendas.por-dia' });
      // Depois de gravado, o widget passa a exibir os dados.
      await waitFor(() => expect(screen.getByTestId('widget-line-1').dataset.state).toBe('ready'));
    }, 15_000);

    // Cenários (spec designer, "Parâmetro pelo tipo"): Dimensões escolhidas da lista; Sim ou não.
    it('parâmetro com opções vira lista de escolha, na ordem escolhida, e boolean vira interruptor', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Linha' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
      await esperar(20);
      await escolher('Dataset', 'Faturamento por dia · vendas.por-dia');
      await escolher('dimensoes', 'Supervisor');
      // A lista da escolha múltipla continua aberta depois da primeira escolha.
      fireEvent.click(screen.getByRole('option', { name: 'Cidade', hidden: true }));
      await act(async () => {});
      fireEvent.click(within(screen.getByTestId('widget-data')).getByLabelText('somenteAtivos'));
      await esperar();
      const put = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard;
      expect(put.widgets.find((w) => w.id === 'line-1')!.data!.params)
        .toEqual({ filial: '{{filial}}', dimensoes: ['supervisor', 'cidade'], somenteAtivos: true });
    }, 15_000);

    // Cenário (spec designer, "Parâmetro pelo tipo"): Parâmetro ligado a variável.
    it('parâmetro ligado a variável continua como referência, mesmo com opções', async () => {
      const s = servidor({ extras: [{ id: 'lv', type: 'line', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } },
        data: { dataset: 'vendas.por-dia', params: { dimensoes: '{{dimensoes}}' }, mapping: { category: 'dia', value: 'valor' } } } as never] });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-lv'));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
      await esperar(20);
      const campo = within(screen.getByTestId('widget-data')).getByTestId('param-dimensoes') as HTMLInputElement;
      expect(campo.value).toBe('{{dimensoes}}');
    }, 15_000);

    // Cenários (spec designer, "Troca de dataset"): Mesmo parâmetro; Parâmetro que não existe mais.
    it('trocar o dataset mantém o parâmetro no documento; o que não vale mais some do documento e da tela', async () => {
      const metrica = (key: string, tipo: 'date' | 'string') => ({ key, name: key, type: 'provider' as const,
        params: [{ name: 'de', type: tipo, required: true }], output: [{ field: 'mes', role: 'time' as const }, { field: 'valor', role: 'measure' as const }] });
      const s = servidor({ datasets: [metrica('faturamento', 'date'), metrica('clientes', 'date'), metrica('avulso', 'string')],
        extras: [{ id: 'lt', type: 'line', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } },
          data: { dataset: 'faturamento', params: { de: '2026-01-01' }, mapping: { category: 'mes', value: 'valor' } } } as never] });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-lt'));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
      await esperar(20);
      const campo = () => within(screen.getByTestId('widget-data')).getByTestId('param-de') as HTMLInputElement;
      const gravado = () => (s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard).widgets.find((w) => w.id === 'lt')!.data!;

      await escolher('Dataset', 'clientes · clientes');
      await esperar();
      expect(campo().value).toBe('2026-01-01');
      expect(gravado()).toEqual({ dataset: 'clientes', params: { de: '2026-01-01' }, mapping: { category: 'mes', value: 'valor' } });

      await escolher('Dataset', 'avulso · avulso');
      await esperar();
      expect(campo().value).toBe('');
      expect(gravado().params).toEqual({});
    }, 15_000);

    it('widget de conteúdo avisa que não usa dados', async () => {
      montar(servidor().fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w2'));
      fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
      expect(screen.getByTestId('right-panel').textContent).toContain('Este widget não usa dados de dataset.');
    });
  });

  describe('configuração do painel', () => {
    const ultimo = (s: ReturnType<typeof servidor>) => s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)?.corpo as Dashboard | undefined;

    it('sem seleção, mostra o painel: esquema, paleta, espaçamento e atualização com o mínimo do tenant', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      const painel = screen.getByTestId('dashboard-settings');
      expect(painel.textContent).toContain('Grade · 24 colunas');
      fireEvent.change(within(painel).getByLabelText('Espaçamento (px)'), { target: { value: '12' } });
      const atualizacao = within(painel).getByLabelText('Atualização automática (s)');
      fireEvent.change(atualizacao, { target: { value: '10' } });
      expect(painel.textContent).toContain('O mínimo é 30 s.');
      fireEvent.blur(atualizacao);
      fireEvent.change(atualizacao, { target: { value: '120' } });
      fireEvent.blur(atualizacao);
      await esperar();
      const doc = ultimo(s)!;
      expect(doc.layout.gap).toBe(12);
      expect(doc.refresh).toEqual({ intervalSeconds: 120 });
      fireEvent.change(atualizacao, { target: { value: '' } });
      fireEvent.blur(atualizacao);
      await esperar();
      expect(ultimo(s)!.refresh).toBeUndefined();
      fireEvent.click(screen.getByTestId('undo'));
      await esperar();
      expect(ultimo(s)!.refresh).toEqual({ intervalSeconds: 120 });
    }, 15_000);
  });

  describe('filtros: controles e pré-visualização', () => {
    const ultimo = (s: ReturnType<typeof servidor>) => s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)?.corpo as Dashboard | undefined;

    it('controle: o campo Variável oferece as variáveis globais e grava a escolhida', async () => {
      const s = servidor();
      montar(s.fetch);
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'Seleção' }));
      await act(async () => {});
      const campo = within(screen.getByTestId('widget-form')).getByLabelText('Variável', { selector: 'input' }) as HTMLInputElement;
      fireEvent.click(campo);
      const lista = await waitFor(() => document.getElementById(campo.getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: 'filial', hidden: true }));
      await esperar();
      expect(ultimo(s)!.widgets.find((w) => w.id === 'select-1')!.props).toEqual({ variable: 'filial' });
    }, 15_000);

    // Cenário: Clique filtra o painel — a pré-visualização aplica o filtro cruzado.
    it('pré-visualizar grava o rascunho e roda o visualizador: o select do widget filtra quem usa {{filial}}', async () => {
      const seletor = definicao('seletor', ({ emit }) => <button onClick={() => emit('select', { field: 'filial', value: 'ldb' })}>escolher</button>,
        { events: [{ name: 'select', label: { 'pt-BR': 'Seleção' } }] });
      const s = servidor();
      montar(s.fetch, { widgets: [...builtinWidgets, seletor] });
      await esperar();
      fireEvent.click(within(screen.getByTestId('widget-library')).getByRole('button', { name: 'seletor' }));
      await act(async () => {});
      fireEvent.click(screen.getByRole('tab', { name: 'Interação' }));
      const campo = screen.getByLabelText('Ao selecionar um item', { selector: 'input' }) as HTMLInputElement;
      fireEvent.click(campo);
      const lista = await waitFor(() => document.getElementById(campo.getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: 'Gravar em variável: filial', hidden: true }));
      await act(async () => {});

      fireEvent.click(screen.getByRole('button', { name: 'Pré-visualizar' }));
      await esperar();
      const previa = screen.getByTestId('editor-preview');
      expect(ultimo(s)!.widgets.find((w) => w.id === 'seletor-1')!.interactions).toEqual([{ event: 'select', variable: 'filial' }]);
      const antes = s.chamadas.filter((c) => c.url.endsWith('/data')).length;
      fireEvent.click(within(previa).getByRole('button', { name: 'escolher' }));
      await esperar();
      const depois = s.chamadas.filter((c) => c.url.endsWith('/data')).slice(antes);
      expect(depois.map((c) => c.corpo)).toEqual([{ dashboardId: 'd1', widgetId: 'w1', dataset: 'vendas.total', params: { filial: 'ldb' } }]);
      // Sem selo de publicação na pré-visualização.
      expect(previa.textContent).not.toContain('Publicado');
    }, 15_000);
  });

  describe('filtros globais', () => {
    const linha = { id: 'w3', type: 'line', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } },
      data: { dataset: 'vendas.por-dia', mapping: { category: 'dia', value: 'valor' } } };
    const kpi2 = { id: 'w4', type: 'kpi-card', typeVersion: 1, placement: { lg: { x: 18, y: 0, w: 6, h: 6 } },
      data: { dataset: 'vendas.total', mapping: { value: 'pedidos' } } };

    // Cenário: Filtro de período — marcar dois widgets; mudar o filtro recarrega só esses dois.
    it('marcar widgets no filtro liga os parâmetros; na pré-visualização, mudar o filtro recarrega só eles', async () => {
      const s = servidor({ extras: [linha, kpi2] });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-filters'));
      const gerente = await screen.findByTestId('filters-manager');
      const filtro = gerente.querySelector('[data-filter="f1"]') as HTMLElement;
      expect(filtro.textContent).toContain('afeta 0 widgets');
      fireEvent.click(within(filtro).getByLabelText(/w1$/));
      fireEvent.click(within(filtro).getByLabelText(/w3$/));
      await act(async () => {});
      expect(filtro.textContent).toContain('afeta 2 widgets');
      fireEvent.click(within(gerente).getByRole('button', { name: 'Fechar' }));
      await esperar();
      const gravado = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard;
      expect(gravado.filters).toEqual([{ id: 'f1', variable: 'filial', targets: ['w1', 'w3'] }]);
      expect(gravado.widgets.find((w) => w.id === 'w3')!.data!.params).toEqual({ filial: '{{filial}}' });
      expect(gravado.widgets.find((w) => w.id === 'w4')!.data!.params).toBeUndefined();

      fireEvent.click(screen.getByRole('button', { name: 'Pré-visualizar' }));
      await esperar();
      const antes = s.chamadas.filter((c) => c.url.endsWith('/data')).length;
      const campo = within(screen.getByTestId('editor-preview')).getByTestId('filter-f1');
      fireEvent.change(campo, { target: { value: 'ldb' } });
      await esperar();
      const novos = s.chamadas.filter((c) => c.url.endsWith('/data')).slice(antes).map((c) => (c.corpo as { widgetId: string }).widgetId);
      expect(novos.sort()).toEqual(['w1', 'w3']);
    }, 20_000);
  });

  describe('versões e publicação', () => {
    const valido = (d: Dashboard): Dashboard => ({ ...d, widgets: d.widgets.map((w) => (w.id === 'w1' ? { ...w, data: { ...w.data!, params: { ...w.data!.params, periodo: 'mes' } } } : w)) });
    const posts = (s: ReturnType<typeof servidor>, fim: string) => s.chamadas.filter((c) => c.metodo === 'POST' && c.url.endsWith(fim));

    // Cenário: Painel com problema.
    it('painel com widget sem dataset obrigatório não publica; o problema leva ao widget', async () => {
      const linha = { id: 'w3', type: 'line', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } } };
      const s = servidor({ ajuste: valido, extras: [linha] });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const lista = await screen.findByTestId('publish-problems');
      expect(lista.textContent).toContain('Escolha um dataset na aba Dados.');
      expect(screen.queryByTestId('publish-targets')).toBeNull();
      fireEvent.click(lista.querySelector('[data-problem-widget="w3"]')!);
      await esperar();
      expect(screen.getByTestId('widget-w3').closest('[data-cell]')!.getAttribute('data-selected')).toBe('true');
      expect(posts(s, '/releases')).toHaveLength(0);
    }, 15_000);

    it('violações do núcleo também viram a lista, apontando o widget pelo caminho', async () => {
      const s = servidor({ ajuste: valido, violacoes: [{ path: '$.widgets[0].data.dataset', code: 'dataset.not-allowed', dataset: 'vendas.total' }] });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      await screen.findByTestId('publish-targets');
      fireEvent.change(within(screen.getByTestId('publish-targets')).getByLabelText('Slot'), { target: { value: 'home' } });
      fireEvent.click(screen.getByTestId('confirm-publish'));
      const lista = await screen.findByTestId('publish-problems');
      expect(lista.querySelector('[data-problem-widget="w1"]')!.textContent).toContain('dataset.not-allowed');
    }, 15_000);

    // Cenários: Publicação com destino; Sem diretório.
    it('sem diretório, publica com papel e slot digitados; exige ao menos um destino', async () => {
      const s = servidor({ ajuste: valido });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      expect((screen.getByTestId('confirm-publish') as HTMLButtonElement).disabled).toBe(true);
      fireEvent.change(within(destinos).getByLabelText('Papel'), { target: { value: 'supervisor' } });
      fireEvent.change(within(destinos).getByLabelText('Slot'), { target: { value: 'home.supervisor' } });
      fireEvent.click(screen.getByTestId('confirm-publish'));
      await esperar();
      expect(posts(s, '/releases').at(-1)!.corpo).toEqual({ targets: [{ slot: 'home.supervisor', role: 'supervisor', userId: null }] });
      expect(screen.getByTestId('publish-dialog').textContent).toContain('Publicado como publicação 2.');
    }, 15_000);

    it('com diretório, sugere os papéis do hospedeiro', async () => {
      const s = servidor({ ajuste: valido, diretorio: { role: [{ value: 'SUPERVISOR', label: 'Supervisor de vendas' }] } });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      const papel = within(destinos).getByLabelText('Papel') as HTMLInputElement;
      fireEvent.change(papel, { target: { value: 'SUP' } });
      await esperar(300);
      fireEvent.focus(papel);
      fireEvent.click(papel);
      const lista = await waitFor(() => document.getElementById(papel.getAttribute('aria-controls') ?? '')!);
      fireEvent.click(within(lista).getByRole('option', { name: 'Supervisor de vendas · SUPERVISOR', hidden: true }));
      expect(papel.value).toBe('SUPERVISOR');
      expect(s.chamadas.some((c) => c.url.includes('/release-targets?kind=role&q=SUP'))).toBe(true);
    }, 15_000);

    // Cenário: Slots do tenant.
    it('sem diretório, sugere os slots de publish.slots', async () => {
      const s = servidor({ ajuste: valido, parametros: { 'publish.slots': ['cargo.cd', 'home'] } });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      const slot = within(destinos).getByLabelText('Slot') as HTMLInputElement;
      fireEvent.change(slot, { target: { value: 'CARGO' } });
      await esperar(300);
      fireEvent.focus(slot);
      fireEvent.click(slot);
      const lista = await waitFor(() => document.getElementById(slot.getAttribute('aria-controls') ?? '')!);
      expect(within(lista).getAllByRole('option', { hidden: true }).map((o) => o.textContent)).toEqual(['cargo.cd']);
      fireEvent.click(within(lista).getByRole('option', { name: 'cargo.cd', hidden: true }));
      expect(slot.value).toBe('cargo.cd');
    }, 15_000);

    // Cenário: Valor já completo.
    it('com o slot já completo, a lista não traz a sugestão idêntica', async () => {
      const s = servidor({ ajuste: valido, parametros: { 'publish.slots': ['cargo.cd', 'cargo.cd.norte'] } });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      const slot = within(destinos).getByLabelText('Slot') as HTMLInputElement;
      fireEvent.change(slot, { target: { value: 'Cargo.CD ' } });
      await esperar(300);
      fireEvent.focus(slot);
      fireEvent.click(slot);
      const lista = await waitFor(() => document.getElementById(slot.getAttribute('aria-controls') ?? '')!);
      expect(within(lista).getAllByRole('option', { hidden: true }).map((o) => o.textContent)).toEqual(['cargo.cd.norte']);

      fireEvent.change(slot, { target: { value: 'cargo.cd.norte' } });
      await esperar(300);
      expect(document.getElementById(slot.getAttribute('aria-controls') ?? '')?.querySelectorAll('[role=option]').length ?? 0).toBe(0);
    }, 15_000);

    it('histórico: salvar versão, restaurar (troca o rascunho) e reverter publicação', async () => {
      const s = servidor({ ajuste: valido });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-history'));
      const versoes = await screen.findByTestId('versions');
      fireEvent.change(within(versoes).getByLabelText('Nome da versão (opcional)'), { target: { value: 'Antes da campanha' } });
      fireEvent.click(screen.getByTestId('create-version'));
      await esperar();
      expect(posts(s, '/versions').at(-1)!.corpo).toEqual({ label: 'Antes da campanha' });
      expect(screen.getByTestId('versions').textContent).toContain('Versão 2 · Antes da campanha');

      fireEvent.click(screen.getByRole('button', { name: 'Restaurar a versão 1' }));
      fireEvent.click(screen.getByRole('button', { name: 'Substituir o rascunho' }));
      await esperar();
      expect(screen.getByTestId('dashboard-name').textContent).toBe('Vendas (v1)');
      // Restaurar não entra no desfazer: o rascunho do servidor é o novo ponto de partida.
      expect((screen.getByTestId('undo') as HTMLButtonElement).disabled).toBe(true);

      fireEvent.click(screen.getByRole('tab', { name: 'Publicações' }));
      const pubs = screen.getByTestId('releases');
      expect(pubs.querySelector('[data-release="1"]')!.textContent).toContain('Ativa');
      expect(pubs.textContent).toContain('home.vendedor · VENDEDOR · qualquer');
    }, 15_000);

    it('reverter reativa a publicação anterior, com confirmação', async () => {
      const s = servidor({ ajuste: valido });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      fireEvent.change(within(destinos).getByLabelText('Slot'), { target: { value: 'home' } });
      fireEvent.click(screen.getByTestId('confirm-publish'));
      await esperar();
      fireEvent.click(within(screen.getByTestId('publish-dialog')).getByRole('button', { name: 'Fechar' }));
      fireEvent.click(screen.getByTestId('open-history'));
      await screen.findByTestId('versions');
      fireEvent.click(screen.getByRole('tab', { name: 'Publicações' }));
      expect(screen.getByTestId('releases').querySelector('[data-release="2"]')!.textContent).toContain('Ativa');
      fireEvent.click(screen.getByRole('button', { name: 'Reverter para a publicação 1' }));
      fireEvent.click(screen.getByRole('button', { name: 'Reativar esta publicação' }));
      await esperar();
      expect(posts(s, '/releases/r1/revert')).toHaveLength(1);
      expect(screen.getByTestId('releases').querySelector('[data-release="1"]')!.textContent).toContain('Ativa');
    }, 15_000);

    // ADR-024, item 6: os links de exibição de cada publicação abrem a partir do histórico.
    it('links de exibição abrem pela publicação no histórico', async () => {
      const s = servidor({ ajuste: valido });
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-publish'));
      const destinos = await screen.findByTestId('publish-targets');
      fireEvent.change(within(destinos).getByLabelText('Slot'), { target: { value: 'home' } });
      fireEvent.click(screen.getByTestId('confirm-publish'));
      await esperar();
      fireEvent.click(within(screen.getByTestId('publish-dialog')).getByRole('button', { name: 'Fechar' }));
      fireEvent.click(screen.getByTestId('open-history'));
      await screen.findByTestId('versions');
      fireEvent.click(screen.getByRole('tab', { name: 'Publicações' }));
      fireEvent.click(screen.getByRole('button', { name: 'Links de exibição da publicação 2' }));
      expect(await screen.findByTestId('display-links')).toBeTruthy();
      expect(s.chamadas.some((c) => c.url.endsWith('/releases/r2/display-links'))).toBe(true);
    }, 15_000);
  });

  // Cenário: Exportação desligada (no editor).
  it('exportar como imagem aparece no cabeçalho e some com export.image.enabled desligado', async () => {
    const ligado = montar(servidor().fetch);
    await esperar();
    expect(within(screen.getByTestId('designer-header')).getByTestId('export-image')).toBeTruthy();
    ligado.unmount();
    montar(servidor({ parametros: { 'export.image.enabled': false } }).fetch);
    await esperar();
    expect(within(screen.getByTestId('designer-header')).queryByTestId('export-image')).toBeNull();
  });

  // Catálogo que não carrega: a aba diz o que falhou e permite tentar de novo (antes: "erro inesperado").
  it('aba Dados: falha no catálogo mostra o que falhou e tenta de novo', async () => {
    montar(servidor({ falhasDatasets: 1 }).fetch);
    await esperar();
    fireEvent.click(screen.getByTestId('widget-w1'));
    fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
    const erro = within(screen.getByTestId('right-panel')).getByTestId('datasets-error');
    expect(erro.textContent).toContain('Não foi possível carregar o catálogo de datasets.');
    expect(erro.textContent).toContain('O servidor respondeu com o status 404.');
    fireEvent.click(within(erro).getByRole('button', { name: 'Tentar de novo' }));
    await esperar();
    // Uma nova tentativa vale para o editor todo: a aba Datasets também se recupera.
    expect(screen.queryAllByTestId('datasets-error')).toHaveLength(0);
    expect(screen.getByTestId('widget-data').textContent).toContain('compatíveis com este widget');
  });

  // A aba do painel direito não volta ao padrão quando o autor seleciona outro widget.
  it('a aba aberta (Dados, Estilo, Interação) continua ao selecionar outro widget', async () => {
    montar(servidor().fetch);
    await esperar();
    fireEvent.click(screen.getByTestId('widget-w1'));
    fireEvent.click(screen.getByRole('tab', { name: 'Dados' }));
    expect(screen.getByRole('tab', { name: 'Dados' }).getAttribute('aria-selected')).toBe('true');
    fireEvent.click(screen.getByTestId('widget-w2'));
    await act(async () => {});
    expect(screen.getByRole('tab', { name: 'Dados' }).getAttribute('aria-selected')).toBe('true');
    fireEvent.click(screen.getByRole('tab', { name: 'Interação' }));
    fireEvent.click(screen.getByTestId('widget-w1'));
    await act(async () => {});
    expect(screen.getByRole('tab', { name: 'Interação' }).getAttribute('aria-selected')).toBe('true');
  });

  describe('barra com ícones (add-custom-icons)', () => {
    // Cenário: Dica no botão de publicar.
    it('botões só com ícone: nome acessível e imagem decorativa', async () => {
      montar(servidor().fetch);
      await esperar();
      const publicar = screen.getByRole('button', { name: 'Publicar' });
      expect(publicar.textContent).toBe('');
      expect(publicar.querySelector('img')!.getAttribute('src')).toBe(DEFAULT_ICONS.publish);
      expect(publicar.querySelector('img')!.getAttribute('alt')).toBe('');
      // A dica no foco do teclado é conferida no Chromium (e2e/editor): o happy-dom não posiciona a dica.
      // Filtros: contagem no selo e no nome.
      expect(screen.getByTestId('open-filters').getAttribute('aria-label')).toBe('Filtros (1)');
    });

    // Cenário: Ícone do hospedeiro.
    it('o hospedeiro troca ícones por nome, com URL ou elemento React; os outros ficam com o padrão', async () => {
      montar(servidor().fetch, { icons: { publish: <svg data-testid="meu-icone" />, history: '/icones/historico.svg' } });
      await esperar();
      const publicar = screen.getByRole('button', { name: 'Publicar' });
      expect(within(publicar).getByTestId('meu-icone')).toBeTruthy();
      expect(screen.getByTestId('open-history').querySelector('img')!.getAttribute('src')).toBe('/icones/historico.svg');
      expect(screen.getByTestId('open-filters').querySelector('img')!.getAttribute('src')).toBe(DEFAULT_ICONS.filters);
    });
  });

  describe('biblioteca com ícones (add-library-icons)', () => {
    // Cenário: Ladrilho da biblioteca.
    it('cada tipo em ladrilho com o ícone do pacote e o nome embaixo; o hospedeiro troca por widget:<tipo>', async () => {
      const proprio = definicao('meu-widget', () => <span>x</span>, { icon: 'https://cdn.exemplo/meu.svg' });
      const semIcone = definicao('outro', () => <span>y</span>);
      montar(servidor().fetch, { widgets: [...builtinWidgets, proprio, semIcone], icons: { 'widget:line': <svg data-testid="linha-do-hospedeiro" /> } });
      await esperar();
      const biblioteca = screen.getByTestId('widget-library');
      const area = within(biblioteca).getByTestId('library-area');
      expect(area.querySelector('img')!.getAttribute('src')).toBe(WIDGET_ICONS.area);
      expect(area.textContent).toBe('Área');
      expect(within(biblioteca).getByRole('button', { name: 'Área' })).toBe(area);
      expect(within(within(biblioteca).getByTestId('library-line')).getByTestId('linha-do-hospedeiro')).toBeTruthy();
      expect(within(biblioteca).getByTestId('library-meu-widget').querySelector('img')!.getAttribute('src')).toBe('https://cdn.exemplo/meu.svg');
      expect(within(biblioteca).getByTestId('library-outro').textContent).toContain('OU');
    });
  });

  // add-blueprint, 3.2 e 3.3: tela "blueprint" do contrato, paleta, lista de widgets e desfazer.
  describe('blueprint', () => {
    // Tarefa 4.3: console de depuração na pré-visualização, com passos e erros do motor.
    it('pré-visualizar mostra o console do blueprint com os passos e o erro de expressão; limpar esvazia', async () => {
      const seletor = definicao('seletor', ({ emit }) => <button onClick={() => emit('select', { field: 'filial', value: 'ldb' })}>escolher</button>,
        { events: [{ name: 'select', label: { 'pt-BR': 'Seleção' } }] });
      const s = servidor({
        extras: [{ id: 'sel', type: 'seletor', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } } }],
        ajuste: (d) => ({ ...d, blueprint: { nodes: [
          { id: 'n1', kind: 'widget', ref: 'sel', x: 0, y: 0 },
          { id: 'n2', kind: 'variable', key: 'filial', expr: 'valor.value', x: 0, y: 0 },
          { id: 'n3', kind: 'transform', expr: 'valor.value / 0', x: 0, y: 0 },
        ], edges: [{ from: 'n1:select', to: 'n2:set' }, { from: 'n1:select', to: 'n3:in' }] } }),
      });
      montar(s.fetch, { widgets: [...builtinWidgets, seletor] });
      await esperar();
      fireEvent.click(screen.getByRole('button', { name: 'Pré-visualizar' }));
      await esperar();
      const consoleDoBlueprint = screen.getByTestId('blueprint-console');
      expect(consoleDoBlueprint.textContent).toContain('Interaja com o painel');
      fireEvent.click(within(screen.getByTestId('editor-preview')).getByRole('button', { name: 'escolher' }));
      await esperar();
      const linhas = within(consoleDoBlueprint).getAllByRole('listitem');
      expect(linhas.map((l) => l.textContent)).toEqual([
        '#1 n2 · set ← {"field":"filial","value":"ldb"}',
        '#1 n3 · in ← {"field":"filial","value":"ldb"}',
        expect.stringMatching(/^#1 n3: .+ \(posição \d+\)$/),
      ]);
      expect(linhas[2]!.getAttribute('data-type')).toBe('error');
      fireEvent.click(within(consoleDoBlueprint).getByRole('button', { name: 'Limpar' }));
      expect(within(consoleDoBlueprint).queryAllByRole('listitem')).toHaveLength(0);
    }, 15_000);

    const abrir = async () => {
      fireEvent.click(await screen.findByTestId('open-blueprint'));
      await act(async () => {});
      return document.querySelector('[data-screen="blueprint"]')!;
    };

    it('abre a tela do contrato e acrescenta nós pela paleta e pela lista de widgets, com desfazer', async () => {
      const s = servidor();
      montar(s.fetch);
      const tela = await abrir();
      expect(tela).toBeTruthy();
      for (const id of ['blueprint-canvas', 'blueprint-props', 'blueprint-palette']) expect(screen.getByTestId(id)).toBeTruthy();
      expect(screen.getByTestId('blueprint-count').textContent).toBe('0 nós, 0 ligações');

      fireEvent.click(screen.getByTestId('palette-condition'));
      fireEvent.click(screen.getByTestId('palette-widget-w1'));
      await act(async () => {});
      expect(screen.getByTestId('node-n1').getAttribute('data-kind')).toBe('condition');
      expect(screen.getByTestId('node-n2').getAttribute('data-kind')).toBe('widget');
      // O cartão de KPI tem dataset: recebe a ação recarregar.
      expect(screen.getByTestId('port-n2-recarregar')).toBeTruthy();
      expect(screen.getByTestId('port-n1-true')).toBeTruthy();

      await esperar();
      const put = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!;
      expect((put.corpo as Dashboard).blueprint?.nodes?.map((n) => [n.id, n.kind, n.expr ?? n.ref])).toEqual([['n1', 'condition', 'valor'], ['n2', 'widget', 'w1']]);

      fireEvent.click(screen.getByTestId('undo'));
      await act(async () => {});
      expect(screen.queryByTestId('node-n2')).toBeNull();

      // Voltar ao designer.
      fireEvent.click(screen.getByTestId('open-blueprint'));
      await act(async () => {});
      expect(document.querySelector('[data-screen="designer-grid"]')).toBeTruthy();
    });

    it('nó que não tem como nascer válido fica desabilitado; com a rota declarada, habilita', async () => {
      montar(servidor().fetch);
      await abrir();
      expect((screen.getByTestId('palette-navigate') as HTMLButtonElement).disabled).toBe(true);
      expect((screen.getByTestId('palette-variable') as HTMLButtonElement).disabled).toBe(false);
    });

    it('com a rota declarada, navegar nasce com ela', async () => {
      const s = servidor({ parametros: { 'blueprint.navigate-routes': ['clientes.detalhe'] } });
      montar(s.fetch);
      await abrir();
      fireEvent.click(screen.getByTestId('palette-navigate'));
      await esperar();
      const put = s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!;
      expect((put.corpo as Dashboard).blueprint?.nodes?.[0]?.target).toEqual({ type: 'route', route: 'clientes.detalhe' });
    });

    // add-blueprint, 3.4. Cenário: Tentativa de acesso ao navegador — o editor marca a expressão como inválida.
    it('valida a expressão ao digitar e só grava a válida', async () => {
      const s = servidor();
      montar(s.fetch);
      await abrir();
      fireEvent.click(screen.getByTestId('palette-condition'));
      await esperar();
      const campo = within(screen.getByTestId('prop-expr')).queryByRole('textbox') ?? screen.getByTestId('prop-expr');
      fireEvent.change(campo, { target: { value: 'window.location' } });
      expect(screen.getByText(/Expressão inválida: nome desconhecido/)).toBeTruthy();
      fireEvent.blur(campo);
      await esperar();
      const ultima = () => (s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard).blueprint?.nodes?.[0]?.expr;
      expect(ultima()).toBe('valor');

      fireEvent.change(campo, { target: { value: 'valor.total > 100000' } });
      expect(screen.getByText('Expressão válida')).toBeTruthy();
      fireEvent.keyDown(campo, { key: 'Enter' });
      await esperar();
      expect(ultima()).toBe('valor.total > 100000');
      // O nó mostra a expressão gravada.
      expect(screen.getByTestId('node-n1').textContent).toContain('valor.total > 100000');
    });

    it('recusa intervalo do temporizador abaixo de data.min-refresh', async () => {
      const s = servidor({ parametros: { 'data.min-refresh': '90s' } });
      montar(s.fetch);
      await abrir();
      fireEvent.click(screen.getByTestId('palette-timer'));
      await esperar();
      const campo = screen.getByTestId('prop-interval');
      expect((campo as HTMLInputElement).value).toBe('90 s');
      fireEvent.change(campo, { target: { value: '30' } });
      fireEvent.blur(campo);
      await esperar();
      expect(screen.getByText('Número inteiro de segundos, no mínimo 90.')).toBeTruthy();
      expect((s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard).blueprint?.nodes?.[0]?.intervalSeconds).toBe(90);
    });

    it('liga e desfaz a ligação pelo painel, sem o mouse no grafo', async () => {
      const s = servidor();
      montar(s.fetch);
      await abrir();
      fireEvent.click(screen.getByTestId('palette-transform'));
      fireEvent.click(screen.getByTestId('palette-condition'));
      await act(async () => {});
      // n2 (condição) selecionado; liga a saída "verdadeiro" à entrada de n1 (transformar).
      fireEvent.click(screen.getByTestId('prop-edge-to'));
      fireEvent.click(await screen.findByRole('option', { name: 'Transformar · entrada', hidden: true }));
      fireEvent.click(screen.getByTestId('prop-edge-add'));
      await esperar();
      const ligacoes = () => (s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)!.corpo as Dashboard).blueprint?.edges;
      expect(ligacoes()).toEqual([{ from: 'n2:true', to: 'n1:in' }]);
      expect(screen.getByTestId('prop-edge').textContent).toContain('Condição · verdadeiro → Transformar · entrada');
      fireEvent.click(screen.getByRole('button', { name: /Remover a ligação/ }));
      await esperar();
      expect(ligacoes()).toEqual([]);
    });

    it('destaca o nó órfão e avisa que a publicação fica bloqueada (spec blueprint, "Widget removido")', async () => {
      montar(servidor({ ajuste: (d) => ({ ...d, blueprint: { nodes: [{ id: 'n1', kind: 'widget', ref: 'w9', x: 0, y: 0 }], edges: [] } }) }).fetch);
      await abrir();
      expect(screen.getByTestId('node-n1').getAttribute('data-orphan')).toBe('true');
      expect(within(screen.getByTestId('blueprint-props')).getByRole('alert').textContent).toContain('Nós órfãos: 1');
    });
  });

  // add-design-assistant, grupo 4: gaveta, camada de rascunho, aceitar como um passo de desfazer, ajustar, descartar,
  // pergunta e pedido sobre a seleção.
  describe('assistente', () => {
    type Chamada = { metodo: string; url: string; corpo?: unknown };
    const sse = (eventos: [string, unknown][]) => new Response(new ReadableStream<Uint8Array>({
      start(c) {
        const enc = new TextEncoder();
        for (const [nome, dado] of eventos) c.enqueue(enc.encode(`event:${nome}\ndata:${JSON.stringify(dado)}\n\n`));
        c.close();
      },
    }), { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
    const json = (st: number, b?: unknown) => new Response(b === undefined ? null : JSON.stringify(b), { status: st, headers: { 'Content-Type': 'application/json' } });

    /** O servidor do editor, mais a API do assistente com as respostas na ordem dada. */
    function comAssistente(respostas: [string, unknown][][]) {
      const s = servidor();
      const assistente: Chamada[] = [];
      let n = 0;
      const fetch = (async (url: RequestInfo | URL, init?: RequestInit) => {
        const u = String(url);
        if (!u.includes('/assistant/')) return s.fetch(url, init);
        const metodo = init?.method ?? 'GET';
        const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
        assistente.push({ metodo, url: u, corpo });
        if (u.includes('/assistant/sessions?dashboardId=')) return json(204);
        if (u.endsWith('/assistant/sessions')) return json(201, { id: 's1', dashboardId: 'd1' });
        if (u.endsWith('/messages')) return sse(respostas[n++] ?? [['done', { tokens: 0, toolCalls: 0 }]]);
        if (u.endsWith('/decision')) return json(200, { draftId: 'r1', summary: 'x', patch: { summary: 'x', ops: [] }, decision: corpo.decision, createdAt: 'x', decidedAt: 'x' });
        return json(404, { code: 'resource.not-found' });
      }) as typeof globalThis.fetch;
      return { ...s, fetch, assistente };
    }

    const medidor = {
      summary: 'Medidor da meta e título novo',
      ops: [
        { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, placement: { lg: { x: 12, y: 0, w: 6, h: 6 } } } },
        { op: 'updateWidget', id: 'w1', set: { 'props.title': 'Receita' } },
      ],
    };
    const comRascunho: [string, unknown][] = [
      ['text', { delta: 'Encontrei metas.supervisor. ' }],
      ['tool', { name: 'proposePatch', status: 'started' }],
      ['tool', { name: 'proposePatch', status: 'finished' }],
      ['draft', { draftId: 'r1', summary: medidor.summary, patch: medidor }],
      ['text', { delta: 'Proponho um medidor.' }],
      ['done', { tokens: 900, toolCalls: 2 }],
    ];

    const pedir = async (texto: string) => {
      const campo = within(screen.getByTestId('assistant')).getByLabelText('Pedido ao assistente');
      fireEvent.change(campo, { target: { value: texto } });
      fireEvent.click(screen.getByTestId('assistant-send'));
      await esperar(120);
    };
    const ids = (s: ReturnType<typeof comAssistente>) => (s.chamadas.filter((c) => c.metodo === 'PUT').at(-1)?.corpo as Dashboard | undefined)
      ?.widgets.map((w) => w.id);

    // Cenário: Aceitar o rascunho — entra no painel e um único desfazer volta tudo.
    it('pedido sobre a seleção vira rascunho por cima do painel; aceitar aplica num passo só de desfazer', async () => {
      const s = comAssistente([comRascunho]);
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('widget-w1'));
      fireEvent.click(screen.getByTestId('open-assistant'));
      await esperar();
      expect(screen.getByTestId('assistant')).toBeTruthy();
      expect(screen.getByTestId('assistant-selection').textContent).toContain('w1');
      await pedir('Adicione um medidor com a meta');

      // Sessão criada com o catálogo do designer; a mensagem leva a seleção.
      const criar = s.assistente.find((c) => c.url.endsWith('/assistant/sessions'))!;
      const catalogo = (criar.corpo as { widgetTypes: { type: string; aiDescription: string }[] }).widgetTypes;
      expect(catalogo.find((w) => w.type === 'gauge')?.aiDescription).toBeTruthy();
      const mensagem = s.assistente.find((c) => c.url.endsWith('/messages'))!;
      expect(mensagem.corpo).toEqual({ text: 'Adicione um medidor com a meta', selection: ['w1'] });

      const gaveta = screen.getByTestId('assistant');
      // Texto antes e depois das ferramentas: duas falas do assistente, com a ferramenta e o rascunho no meio.
      expect([...gaveta.querySelectorAll('[data-role="assistant"]')].map((e) => e.textContent))
        .toEqual(['Encontrei metas.supervisor. ', 'Proponho um medidor.']);
      expect(gaveta.querySelector('[data-role="tool"]')!.getAttribute('data-status')).toBe('finished');
      expect(within(gaveta).getByTestId('assistant-draft').textContent).toContain('Medidor da meta e título novo');
      // Camada de rascunho: o novo e o alterado marcados; nada gravado ainda.
      expect(document.querySelector('[data-cell="novo-1"]')!.getAttribute('data-draft')).toBe('added');
      expect(document.querySelector('[data-cell="w1"]')!.getAttribute('data-draft')).toBe('changed');
      await esperar();
      expect(ids(s) ?? ['w1', 'w2']).toEqual(['w1', 'w2']);

      fireEvent.click(within(gaveta).getByTestId('draft-accept'));
      await esperar();
      expect(document.querySelector('[data-cell][data-draft]')).toBeNull();
      expect(ids(s)).toEqual(['w1', 'w2', 'gauge-1']);
      expect(gaveta.textContent).toContain('Aplicado. A alteração entrou como um passo de desfazer.');
      expect(s.assistente.at(-1)).toMatchObject({ url: '/api/assistant/sessions/s1/drafts/r1/decision', corpo: { decision: 'accepted' } });

      fireEvent.click(screen.getByTestId('undo'));
      await esperar();
      expect(ids(s)).toEqual(['w1', 'w2']);
    });

    // Cenário: Descartar — o painel fica como estava antes do pedido.
    it('descartar deixa o painel como estava e registra a decisão', async () => {
      const s = comAssistente([comRascunho]);
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-assistant'));
      await esperar();
      await pedir('Adicione um medidor');
      fireEvent.click(screen.getByTestId('draft-discard'));
      await esperar();
      expect(document.querySelector('[data-cell="novo-1"]')).toBeNull();
      expect(s.chamadas.filter((c) => c.metodo === 'PUT')).toHaveLength(0);
      expect(s.assistente.at(-1)?.corpo).toEqual({ decision: 'discarded' });
      expect(screen.getByTestId('assistant').textContent).toContain('Descartado. O painel ficou como estava.');
    });

    it('ajustar manda o rascunho em discussão; pergunta e erro aparecem na gaveta', async () => {
      const s = comAssistente([comRascunho,
        [['question', { text: 'Qual período a meta cobre?' }], ['done', { tokens: 100, toolCalls: 1 }]],
        [['error', { code: 'assistant.budget.exceeded' }]]]);
      montar(s.fetch);
      await esperar();
      fireEvent.click(screen.getByTestId('open-assistant'));
      await esperar();
      await pedir('Adicione um medidor');
      fireEvent.click(screen.getByTestId('draft-adjust'));
      await pedir('Use metade da largura');
      const ajuste = s.assistente.filter((c) => c.url.endsWith('/messages'))[1]!;
      expect(ajuste.corpo).toEqual({ text: 'Use metade da largura', draftId: 'r1' });
      expect(screen.getByTestId('assistant-question').textContent).toBe('Qual período a meta cobre?');
      await pedir('Novembro');
      expect(within(screen.getByTestId('assistant')).getByRole('alert').textContent)
        .toContain('A resposta passou do limite desta mensagem.');
    });
  });
});

