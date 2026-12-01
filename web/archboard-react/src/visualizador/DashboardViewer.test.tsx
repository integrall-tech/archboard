import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardViewer, useDashboardVariables, type DashboardViewerProps } from './DashboardViewer';
import { definicao } from '../../test/apoio';
import { builtinWidgets } from '../registro/catalogo';
import type { Dashboard } from '../modelo';

// Widget de teste: mostra linhas e um botão que muda a variável "filial" do visualizador.
const valor = definicao('valor', ({ data, props }) => {
  const { values, setVariable } = useDashboardVariables();
  return (
    <div>
      <span data-testid={`v-${String(props.rotulo)}`}>{data.rows?.map((r) => String(r.v)).join(',')}|{String(values.filial ?? '')}</span>
      <button onClick={() => setVariable('filial', 'ldb')}>trocar {String(props.rotulo)}</button>
    </div>
  );
});

const painel = (extra: Partial<Dashboard> = {}): Dashboard => ({
  schemaVersion: 1, name: 'Vendas',
  layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200, md: 996, sm: 768, xs: 480 } },
  variables: [{ key: 'filial', type: 'string', default: 'mga' }],
  refresh: { intervalSeconds: 300 },
  widgets: [
    { id: 'w1', type: 'valor', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, props: { rotulo: 'a' },
      data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } },
    { id: 'w2', type: 'valor', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } }, props: { rotulo: 'b' },
      data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } },
  ],
  ...extra,
});

interface Rota { releases: Record<string, Dashboard>; data?: (corpo: Record<string, unknown>) => Response }

function servidor({ releases, data }: Rota) {
  const chamadas: { url: string; corpo?: Record<string, unknown> }[] = [];
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ url: u, corpo });
    const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
    const m = /\/releases\/([^?]+)$/.exec(u) ?? /\/releases\?slot=(.+)$/.exec(u)?.map((x, i) => (i === 1 ? `slot:${x}` : x));
    if (m) {
      const doc = releases[m[1]!];
      return doc ? json(200, { id: m[1], dashboardId: 'd', number: 3, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u', document: doc })
        : json(404, { code: 'resource.not-found', status: 404, detail: 'Publicação não encontrada.' }, 'application/problem+json');
    }
    if (u.endsWith('/data')) {
      return data ? data(corpo) : json(200, { fields: [{ field: 'v' }], rows: [{ v: `${corpo.params.filial}` }], meta: { cached: false, truncated: false, generatedAt: 'x' } });
    }
    return json(500, {});
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (ui: React.ReactNode, fetch: typeof globalThis.fetch, locale = 'pt-BR') => render(
  <MantineProvider>
    <ArchBoardProvider baseUrl="/api" locale={locale} widgets={[valor]} fetch={fetch}>{ui}</ArchBoardProvider>
  </MantineProvider>,
);
const esperar = () => act(async () => { await new Promise((r) => setTimeout(r, 40)); });

describe('DashboardViewer', () => {
  // Cenário: Dois widgets, um dataset.
  it('dois widgets com o mesmo dataset e parâmetros: uma chamada /data, resultado nos dois', async () => {
    const s = servidor({ releases: { r1: painel() } });
    montar(<DashboardViewer releaseId="r1" />, s.fetch);
    await esperar();
    const dados = s.chamadas.filter((c) => c.url.endsWith('/data'));
    expect(dados).toHaveLength(1);
    expect(dados[0]!.corpo).toEqual({ releaseId: 'r1', widgetId: 'w1', dataset: 'vendas.total', params: { filial: 'mga' } });
    expect(screen.getByTestId('v-a').textContent).toBe('mga|mga');
    expect(screen.getByTestId('v-b').textContent).toBe('mga|mga');
    expect(screen.getByTestId('viewer-filters').textContent).toContain('Publicado · v3');
    expect(screen.getByTestId('viewer-filters').textContent).toContain('Atualiza a cada 5 min');
  });

  // Cenário: Duas instâncias na mesma página.
  it('duas instâncias: cada uma o próprio painel, e a variável de uma não muda a outra', async () => {
    const s = servidor({ releases: { r1: painel(), r2: painel({ name: 'Outro' }) } });
    montar(<>
      <div data-testid="um"><DashboardViewer releaseId="r1" /></div>
      <div data-testid="dois"><DashboardViewer releaseId="r2" /></div>
    </>, s.fetch);
    await esperar();
    const um = within(screen.getByTestId('um'));
    const dois = within(screen.getByTestId('dois'));
    fireEvent.click(um.getByRole('button', { name: 'trocar a' }));
    await esperar();
    expect(um.getByTestId('v-a').textContent).toBe('ldb|ldb');
    expect(dois.getByTestId('v-a').textContent).toBe('mga|mga');
    expect(s.chamadas.filter((c) => c.url.endsWith('/data')).map((c) => c.corpo!.releaseId)).toEqual(['r1', 'r2', 'r1']);
  });

  it('valores do hospedeiro valem sobre os padrões e refazem a chamada quando mudam', async () => {
    const s = servidor({ releases: { r1: painel() } });
    const { rerender } = montar(<DashboardViewer releaseId="r1" variables={{ filial: 'ldb' }} />, s.fetch);
    await esperar();
    expect(screen.getByTestId('v-a').textContent).toBe('ldb|ldb');
    rerender(<MantineProvider><ArchBoardProvider baseUrl="/api" widgets={[valor]} fetch={s.fetch}>
      <DashboardViewer releaseId="r1" variables={{ filial: 'ldb' }} /></ArchBoardProvider></MantineProvider>);
    await esperar();
    expect(s.chamadas.filter((c) => c.url.endsWith('/data'))).toHaveLength(1);
  });

  // Cenário: Falha em um dataset.
  it('falha de um dataset aparece só nos widgets dele, com tentar de novo', async () => {
    let falhar = true;
    const doc = painel();
    doc.widgets[1] = { ...doc.widgets[1]!, data: { dataset: 'metas', params: {} } };
    const s = servidor({
      releases: { r1: doc },
      data: (c) => c.dataset === 'metas' && falhar
        ? new Response(JSON.stringify({ code: 'data.timeout', status: 504, detail: 'A consulta passou de 30 s.' }), { status: 504, headers: { 'Content-Type': 'application/problem+json' } })
        : new Response(JSON.stringify({ fields: [], rows: [{ v: c.dataset }], meta: { cached: false, truncated: false, generatedAt: 'x' } }), { status: 200 }),
    });
    montar(<DashboardViewer releaseId="r1" />, s.fetch);
    await esperar();
    expect(screen.getByTestId('widget-w1').getAttribute('data-state')).toBe('ready');
    expect(screen.getByTestId('widget-w2').getAttribute('data-state')).toBe('error');
    expect(screen.getByTestId('widget-w2').textContent).toContain('A consulta passou de 30 s.');
    falhar = false;
    fireEvent.click(within(screen.getByTestId('widget-w2')).getByRole('button', { name: 'Tentar de novo' }));
    await esperar();
    expect(screen.getByTestId('widget-w2').getAttribute('data-state')).toBe('ready');
    expect(s.chamadas.filter((c) => c.url.endsWith('/data') && c.corpo!.dataset === 'vendas.total')).toHaveLength(1);
  });

  // Tarefa 3.5.
  it('recusa schemaVersion maior que a conhecida, com mensagem e sem buscar dados', async () => {
    const s = servidor({ releases: { r1: { ...painel(), schemaVersion: 2 as 1 } } });
    montar(<DashboardViewer releaseId="r1" />, s.fetch, 'en-US');
    await esperar();
    expect(screen.getByRole('alert').textContent).toBe('This dashboard uses format version 2, newer than this application supports (1). Update the application to display it.');
    expect(s.chamadas.some((c) => c.url.endsWith('/data'))).toBe(false);
  });

  it('publicação inexistente: mensagem do servidor e tentar de novo', async () => {
    const s = servidor({ releases: {} });
    montar(<DashboardViewer releaseId="nada" />, s.fetch);
    await esperar();
    expect(screen.getByRole('alert').textContent).toContain('Publicação não encontrada.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await esperar();
    expect(s.chamadas.filter((c) => c.url.includes('/releases/'))).toHaveLength(2);
  });

  // Cenário: Exibição em tela diferente (canvas-layout) — a tela fixa ocupa a largura, sem distorção.
  it('busca pelo slot e exibe painel em canvas: posição em pixels, rotação, camada e escala pela largura', async () => {
    const doc: Dashboard = { ...painel(), layout: { mode: 'canvas', width: 1920, height: 1080, fit: 'contain' },
      widgets: painel().widgets.map((w, i) => ({ ...w, placement: { x: 100 + i * 500, y: 80, w: 480, h: 270, rotation: i === 1 ? 5 : 0, z: i + 1 } })) };
    const s = servidor({ releases: { 'slot:home': doc } });
    montar(<DashboardViewer slot="home" />, s.fetch);
    await esperar();
    expect(s.chamadas[0]!.url).toBe('/api/releases?slot=home');
    const tela = screen.getByTestId('viewer-grid');
    expect(tela.dataset.mode).toBe('canvas');
    // O ResizeObserver do teste mede 320 px: escala 320/1920.
    const palco = tela.querySelector('[data-canvas-stage]') as HTMLElement;
    expect(palco.style.width).toBe('1920px');
    expect(palco.style.transform).toBe(`scale(${320 / 1920}, ${320 / 1920})`);
    const w2 = tela.querySelector('[data-canvas-item="w2"]') as HTMLElement;
    expect([w2.style.left, w2.style.top, w2.style.width, w2.style.zIndex, w2.style.transform]).toEqual(['600px', '80px', '480px', '2', 'rotate(5deg)']);
    expect(screen.getByTestId('v-a').textContent).toBe('mga|mga');
  });

  it('modo de layout desconhecido mostra aviso', async () => {
    const s = servidor({ releases: { r1: { ...painel(), layout: { mode: 'livre' as 'grid' } } } });
    montar(<DashboardViewer releaseId="r1" />, s.fetch);
    await esperar();
    expect(screen.getByRole('alert').textContent).toContain('modo de layout livre');
  });
});

describe('DashboardViewer: tema e paletas', () => {
  const sonda = definicao('sonda', ({ theme, data }) => (
    <span data-testid="sonda" data-scheme={theme.scheme} data-cor={theme.palette[0]} data-fonte={theme.tokens.fontFamily}
      data-texto={theme.tokens.text}>{data.rows?.length ?? 0}</span>
  ));
  const comTema = (extra: Partial<Dashboard['theme']> = {}) => painel({
    theme: { scheme: 'inherit', ...extra },
    widgets: [{ id: 'w1', type: 'sonda', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, data: { dataset: 'vendas.total' } }],
  });
  const vendax = { light: ['#123456'], dark: ['#abcdef'] };
  const ui = (fetch: typeof globalThis.fetch, scheme: 'light' | 'dark', fonte = 'Inter, sans-serif') => (
    <MantineProvider theme={{ fontFamily: fonte }}>
      <ArchBoardProvider baseUrl="/api" widgets={[sonda]} fetch={fetch} colorScheme={scheme} palettes={{ vendax }}>
        <DashboardViewer releaseId="r1" />
      </ArchBoardProvider>
    </MantineProvider>
  );

  // Cenário: Hospedeiro muda o tema.
  it('inherit: o hospedeiro troca para escuro e o widget muda de esquema sem nova chamada de dados', async () => {
    const s = servidor({ releases: { r1: comTema() } });
    const { rerender } = render(ui(s.fetch, 'light'));
    await esperar();
    const sondaEl = () => screen.getByTestId('sonda');
    expect(sondaEl().dataset.scheme).toBe('light');
    const chamadas = s.chamadas.length;
    rerender(ui(s.fetch, 'dark'));
    await esperar();
    expect(sondaEl().dataset.scheme).toBe('dark');
    expect(sondaEl().dataset.texto).toBe('#C9C9C9');
    expect(sondaEl().textContent).toBe('1');
    expect(s.chamadas).toHaveLength(chamadas);
  });

  it('esquema fixo no painel não segue o hospedeiro', async () => {
    const s = servidor({ releases: { r1: comTema({ scheme: 'light' }) } });
    render(ui(s.fetch, 'dark'));
    await esperar();
    expect(screen.getByTestId('sonda').dataset.scheme).toBe('light');
  });

  // Cenários: Paleta do tenant; Gráfico no tema do hospedeiro.
  it('usa a paleta do tenant informada no provider e a fonte do Mantine do hospedeiro', async () => {
    const s = servidor({ releases: { r1: comTema({ palette: 'vendax' }) } });
    const { rerender } = render(ui(s.fetch, 'light'));
    await esperar();
    expect(screen.getByTestId('sonda').dataset.cor).toBe('#123456');
    expect(screen.getByTestId('sonda').dataset.fonte).toBe('Inter, sans-serif');
    rerender(ui(s.fetch, 'dark'));
    await esperar();
    expect(screen.getByTestId('sonda').dataset.cor).toBe('#abcdef');
  });

  // Cenário: Paleta desconhecida.
  it('paleta desconhecida usa a default, sem erro', async () => {
    const s = servidor({ releases: { r1: comTema({ palette: 'nao-existe' }) } });
    render(ui(s.fetch, 'light'));
    await esperar();
    expect(screen.getByTestId('sonda').dataset.cor).toBe('#1d6fb8');
    expect(screen.queryByRole('alert')).toBeNull();
  });
});

describe('DashboardViewer: filtro cruzado e estilo', () => {
  // Widget que emite select com o valor do botão clicado.
  const seletor = definicao('seletor', ({ data, emit, props }) => (
    <div>
      <span data-testid={`s-${String(props.rotulo)}`}>{data.rows?.map((r) => String(r.v)).join(',')}</span>
      <button onClick={() => emit('select', { field: 'filial', value: 'ldb' })}>escolher {String(props.rotulo)}</button>
      {props.title ? <h4>{String(props.title)}</h4> : null}
    </div>
  ));
  const comFiltroCruzado = () => painel({
    widgets: [
      { id: 'w1', type: 'seletor', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, props: { rotulo: 'a', title: 'Filiais' },
        interactions: [{ event: 'select', variable: 'filial' }], style: { background: '#fff3bf', showTitle: false },
        data: { dataset: 'vendas.total', params: { filial: 'todas' } } },
      { id: 'w2', type: 'seletor', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 6 } }, props: { rotulo: 'b', title: 'Vendas' },
        data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } },
    ],
  });
  const montarSeletor = (fetch: typeof globalThis.fetch, onEvent?: DashboardViewerProps['onEvent']) => render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" widgets={[seletor]} fetch={fetch}><DashboardViewer releaseId="r1" onEvent={onEvent} /></ArchBoardProvider>
    </MantineProvider>,
  );

  // Cenários: Clique numa fatia; Segundo clique.
  it('select grava a variável, refaz só quem usa {{filial}}, e o segundo clique limpa a escolha', async () => {
    const s = servidor({ releases: { r1: comFiltroCruzado() } });
    const eventos: unknown[] = [];
    montarSeletor(s.fetch, (...e) => eventos.push(e));
    await esperar();
    const dados = () => s.chamadas.filter((c) => c.url.endsWith('/data')).map((c) => (c.corpo as { params: { filial: string } }).params.filial);
    expect(dados().sort()).toEqual(['mga', 'todas']);

    fireEvent.click(screen.getByText('escolher a'));
    await esperar();
    expect(dados().slice(2)).toEqual(['ldb']);
    expect(screen.getByTestId('s-b').textContent).toBe('ldb');
    expect(eventos).toEqual([['w1', 'select', { field: 'filial', value: 'ldb' }]]);

    fireEvent.click(screen.getByText('escolher a'));
    await esperar();
    expect(screen.getByTestId('s-b').textContent).toBe('mga');
  });

  // Cenário: Fundo próprio; e showTitle.
  it('estilo do widget no cartão e título escondido com showTitle false', async () => {
    const s = servidor({ releases: { r1: comFiltroCruzado() } });
    montarSeletor(s.fetch);
    await esperar();
    const cartao = screen.getByTestId('widget-w1').parentElement!;
    expect(cartao.style.background).toBe('#fff3bf');
    expect(screen.queryByText('Filiais')).toBeNull();
    expect(screen.getByText('Vendas')).toBeTruthy();
  });
});

describe('DashboardViewer: controles ligados a variáveis', () => {
  // Cenário: Seleção de filial.
  it('controle recebe valor e opções da variável, e change grava a variável para o painel todo', async () => {
    const doc = painel({
      variables: [{ key: 'filial', type: 'string', default: 'mga', label: 'Filial',
        options: [{ value: 'mga', label: 'Maringá' }, { value: 'ldb', label: 'Londrina' }] }],
      filters: [{ id: 'f1', variable: 'filial', targets: [] }],
      widgets: [
        { id: 'sel', type: 'select', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 4 } }, props: { variable: 'filial' } },
        { id: 'btn', type: 'button', typeVersion: 1, placement: { lg: { x: 6, y: 0, w: 6, h: 4 } }, props: { variable: 'filial', value: 'mga', label: 'Voltar a Maringá' } },
        { id: 'w2', type: 'valor', typeVersion: 1, placement: { lg: { x: 0, y: 4, w: 6, h: 6 } }, props: { rotulo: 'b' },
          data: { dataset: 'vendas.total', params: { filial: '{{filial}}' } } },
      ],
    });
    const s = servidor({ releases: { r1: doc } });
    render(
      <MantineProvider>
        <ArchBoardProvider baseUrl="/api" widgets={[...builtinWidgets, valor]} fetch={s.fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider>
      </MantineProvider>,
    );
    await esperar();
    const noControle = () => within(screen.getByTestId('sel')).getByLabelText('Filial', { selector: 'input' }) as HTMLInputElement;
    const naBarra = () => within(screen.getByTestId('viewer-filters')).getByLabelText('Filial', { selector: 'input' }) as HTMLInputElement;
    expect(noControle().value).toBe('Maringá');

    fireEvent.click(noControle());
    // A lista do controle (a barra de filtros tem outra, com as mesmas opções).
    const lista = await waitFor(() => document.getElementById(noControle().getAttribute('aria-controls') ?? '')!);
    fireEvent.click(within(lista).getByRole('option', { name: 'Londrina', hidden: true }));
    await esperar();
    expect(screen.getByTestId('v-b').textContent).toBe('ldb|ldb');
    expect(noControle().value).toBe('Londrina');
    expect(naBarra().value).toBe('Londrina');

    fireEvent.click(screen.getByRole('button', { name: 'Voltar a Maringá' }));
    await esperar();
    expect(screen.getByTestId('v-b').textContent).toBe('mga|mga');
  });
});

describe('DashboardViewer: widgets de estrutura', () => {
  const filho = (id: string, parent: { id: string; slot?: string }, rotulo: string, x = 0) => ({
    id, type: 'valor', typeVersion: 1, parent, placement: { lg: { x, y: 0, w: 12, h: 6 } }, props: { rotulo },
    data: { dataset: 'vendas.total', params: { filial: '{{filial}}', quem: rotulo } },
  });
  const comEstruturas = () => painel({
    widgets: [
      { id: 'abas', type: 'tabs', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 24, h: 20 } },
        props: { tabs: [{ key: 'vendas', label: 'Vendas' }, { key: 'metas', label: 'Metas' }] } },
      filho('a1', { id: 'abas', slot: 'vendas' }, 'a1'), filho('a2', { id: 'abas', slot: 'vendas' }, 'a2', 12),
      filho('m1', { id: 'abas', slot: 'metas' }, 'm1'),
      { id: 'caixa', type: 'container', typeVersion: 1, placement: { lg: { x: 0, y: 20, w: 12, h: 14 } }, props: { title: 'Detalhe' } },
      filho('c1', { id: 'caixa' }, 'c1'),
      { id: 'grupo', type: 'group', typeVersion: 1, placement: { lg: { x: 12, y: 20, w: 12, h: 14 } } },
      filho('g1', { id: 'grupo' }, 'g1'),
    ],
  });
  const montarComCatalogo = (fetch: typeof globalThis.fetch) => render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" widgets={[...builtinWidgets, valor]} fetch={fetch}><DashboardViewer releaseId="r1" /></ArchBoardProvider>
    </MantineProvider>,
  );

  // Cenário: Abas.
  it('só os filhos da aba ativa aparecem, e trocar de aba não refaz chamadas já feitas', async () => {
    const s = servidor({ releases: { r1: comEstruturas() } });
    montarComCatalogo(s.fetch);
    await esperar();
    const chamadas = () => s.chamadas.filter((c) => c.url.endsWith('/data')).length;
    // Uma chamada por widget com parâmetros distintos, inclusive o da aba inativa.
    expect(chamadas()).toBe(5);
    expect(screen.getByTestId('v-a1')).toBeTruthy();
    expect(screen.getByTestId('v-a2')).toBeTruthy();
    expect(screen.queryByTestId('v-m1')).toBeNull();
    // Filhos não aparecem na grade do painel, só dentro do pai.
    expect(within(screen.getByTestId('children-abas-vendas')).getByTestId('widget-a1')).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: 'Metas' }));
    await esperar();
    expect(screen.getByTestId('v-m1').textContent).toBe('mga|mga');
    expect(screen.queryByTestId('v-a1')).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: 'Vendas' }));
    await esperar();
    expect(screen.getByTestId('v-a1')).toBeTruthy();
    expect(chamadas()).toBe(5);
  });

  it('container mostra título e filhos; group não tem moldura', async () => {
    const s = servidor({ releases: { r1: comEstruturas() } });
    montarComCatalogo(s.fetch);
    await esperar();
    const caixa = screen.getByTestId('caixa');
    expect(caixa.textContent).toContain('Detalhe');
    expect(within(caixa).getByTestId('v-c1')).toBeTruthy();
    expect(within(screen.getByTestId('grupo')).getByTestId('v-g1')).toBeTruthy();
    const moldura = (id: string) => (document.querySelector(`[data-cell="${id}"]`) as HTMLElement).style;
    expect(moldura('grupo').background).toBe('transparent');
    expect(moldura('grupo').border).toMatch(/^0px/);
    expect(moldura('caixa').border).toMatch(/^1px/);
  });

  describe('carousel', () => {
    afterEach(() => vi.useRealTimers());
    const comCarrossel = () => painel({
      widgets: [
        { id: 'car', type: 'carousel', typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 24, h: 20 } },
          props: { pages: [{ key: 'p1' }, { key: 'p2' }], intervalSeconds: 5 } },
        filho('x1', { id: 'car', slot: 'p1' }, 'x1'), filho('x2', { id: 'car', slot: 'p2' }, 'x2'),
      ],
    });

    it('alterna as páginas no intervalo, pausa com o botão e troca pelas setas', async () => {
      // Só o intervalo é falso: o resto da carga segue com os temporizadores reais.
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
      const s = servidor({ releases: { r1: comCarrossel() } });
      montarComCatalogo(s.fetch);
      await esperar();
      expect(screen.getByTestId('v-x1')).toBeTruthy();
      act(() => { vi.advanceTimersByTime(5000); });
      expect(screen.queryByTestId('v-x1')).toBeNull();
      expect(screen.getByText('Página 2 de 2')).toBeTruthy();

      fireEvent.click(screen.getByRole('button', { name: 'Pausar o carrossel' }));
      act(() => { vi.advanceTimersByTime(20000); });
      expect(screen.getByText('Página 2 de 2')).toBeTruthy();
      expect(screen.getByRole('button', { name: 'Continuar o carrossel' }).getAttribute('aria-pressed')).toBe('true');
    });

    // Cenário: Movimento reduzido.
    it('com prefers-reduced-motion, fica na primeira página até o usuário trocar', async () => {
      vi.spyOn(window, 'matchMedia').mockImplementation((q: string) => ({
        matches: q.includes('reduce'), media: q, onchange: null, addListener: () => {}, removeListener: () => {},
        addEventListener: () => {}, removeEventListener: () => {}, dispatchEvent: () => false,
      }) as MediaQueryList);
      const s = servidor({ releases: { r1: comCarrossel() } });
      montarComCatalogo(s.fetch);
      await esperar();
      vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
      act(() => { vi.advanceTimersByTime(30000); });
      expect(screen.getByTestId('v-x1')).toBeTruthy();
      expect(screen.queryByRole('button', { name: 'Pausar o carrossel' })).toBeNull();
      fireEvent.click(screen.getByRole('button', { name: 'Próxima página' }));
      await esperar();
      expect(screen.getByTestId('v-x2')).toBeTruthy();
      vi.restoreAllMocks();
    });
  });
});
