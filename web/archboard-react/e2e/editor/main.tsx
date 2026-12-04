// Página de teste do DashboardEditor: o painel da fase 1 como rascunho, num servidor falso que guarda
// as gravações em memória e conta a revisão. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardEditor, builtinWidgets } from '../../src';
import { fetchFalso as dadosFalsos } from '../fase1/servidor';
import { datasetsDoPrototipo } from '../datasets-prototipo';
import painel from '../fase1/painel.json';
import estruturas from '../fase1/estruturas.json';
import telao from '../fase1/telao.json';

// `?painel=estruturas`: o rascunho com abas, contêiner e carrossel.
// `?painel=telao`: o rascunho em canvas livre (add-free-canvas).
const pedido = new URLSearchParams(location.search).get('painel');
// `?painel=carga`: o telão com 150 widgets numa grade de 15 x 10 (teste de desempenho, tarefa 6.3).
function carga(): unknown {
  const base = telao.widgets.filter((w) => w.type !== 'panel-title');
  const widgets = Array.from({ length: 150 }, (_, i) => {
    const w = base[i % base.length]!;
    return { ...w, id: `${w.id}-${i}`, placement: { x: 8 + (i % 15) * 127, y: 8 + Math.floor(i / 15) * 107, w: 119, h: 99, rotation: 0, z: i + 1 } };
  });
  return { ...telao, name: 'Carga · 150 widgets', widgets };
}
// `?painel=blueprint`: o painel da fase 1 com o grafo do protótipo (tela "blueprint" do contrato, add-blueprint).
function comBlueprint(): unknown {
  return {
    ...painel,
    variables: [...painel.variables, { key: 'vendedor', type: 'string' }],
    blueprint: {
      nodes: [
        { id: 'n1', kind: 'widget', ref: 'ranking-vendedores', x: 30, y: 60 },
        { id: 'n2', kind: 'condition', expr: 'valor.value == variaveis.vendedor', x: 320, y: 60 },
        { id: 'n3', kind: 'popup', target: { type: 'dashboard', slot: 'detalhe.vendedor', variables: { vendedor: 'valor.value' } }, x: 650, y: 20 },
        { id: 'n4', kind: 'variable', key: 'vendedor', expr: 'valor.value', x: 650, y: 130 },
        { id: 'n5', kind: 'timer', intervalSeconds: 60, x: 30, y: 300 },
        { id: 'n6', kind: 'widget', ref: 'kpi-faturamento', x: 320, y: 300 },
      ],
      edges: [
        { from: 'n1:select', to: 'n2:in' }, { from: 'n2:true', to: 'n3:open' },
        { from: 'n2:false', to: 'n4:set' }, { from: 'n5:tick', to: 'n6:recarregar' },
      ],
    },
  };
}
// `?painel=blueprint-execucao`: grafo que roda na pré-visualização (add-blueprint, 5.3). O ranking emite
// `select` com `{ field, value }`: a condição abre o detalhe de "Ana Prado" e, para os outros, grava a
// variável e alterna a visibilidade do medidor.
function comBlueprintEmExecucao(): unknown {
  return {
    ...painel,
    variables: [...painel.variables, { key: 'vendedor', type: 'string' }],
    blueprint: {
      nodes: [
        { id: 'n1', kind: 'widget', ref: 'ranking-vendedores', x: 30, y: 60 },
        { id: 'n2', kind: 'condition', expr: 'valor.value == "Ana Prado"', x: 320, y: 60 },
        { id: 'n3', kind: 'popup', target: { type: 'dashboard', slot: 'detalhe.vendedor', variables: { vendedor: 'valor.value' } }, x: 650, y: 20 },
        { id: 'n4', kind: 'variable', key: 'vendedor', expr: 'valor.value', x: 650, y: 130 },
        { id: 'n5', kind: 'visibility', targets: ['gauge-meta'], x: 900, y: 130 },
      ],
      edges: [
        { from: 'n1:select', to: 'n2:in' }, { from: 'n2:true', to: 'n3:open' },
        { from: 'n2:false', to: 'n4:set' }, { from: 'n4:changed', to: 'n5:toggle' },
      ],
    },
  };
}
let documento: unknown = pedido === 'estruturas' ? estruturas : pedido === 'telao' ? telao : pedido === 'carga' ? carga()
  : pedido === 'blueprint' ? comBlueprint() : pedido === 'blueprint-execucao' ? comBlueprintEmExecucao() : painel;
let revisao = 1;
const publicadas: { id: string; number: number }[] = [];
const linksDeExibicao: { id: string; releaseId: string; status: string; revokedAt: string | null }[] = [];
const json = (status: number, body: unknown, type = 'application/json') =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
// Para os testes: quantas gravações chegaram e com que If-Match.
(window as unknown as { gravacoes: string[] }).gravacoes = [];
(window as unknown as { publicacoes: unknown[] }).publicacoes = [];

(window as unknown as { decisoes: unknown[] }).decisoes = [];
function assistenteFalso(url: string, metodo: string, init?: RequestInit): Response {
  if (url.includes('/assistant/sessions?dashboardId=')) return new Response(null, { status: 204 });
  if (url.endsWith('/assistant/sessions') && metodo === 'POST') return json(201, { id: 's1', dashboardId: 'fase-1' });
  if (url.endsWith('/messages')) {
    const pedido = String(JSON.parse(String(init?.body)).text ?? '');
    const sse = (eventos: [string, unknown][]) => new Response(eventos.map(([nome, dado]) => `event:${nome}\ndata:${JSON.stringify(dado)}\n\n`).join(''),
      { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
    // Pedido vago: o agente pergunta (spec design-assistant; RFC-004, seção 2.1).
    if (pedido.startsWith('Melhore')) {
      return sse([['tool', { name: 'getDashboardContext', status: 'started' }], ['tool', { name: 'getDashboardContext', status: 'finished' }],
        ['question', { text: 'O que você quer melhorar: os indicadores do topo, os gráficos ou a distribuição do layout?' }],
        ['done', { tokens: 900, toolCalls: 2 }]]);
    }
    // Reorganizar: altera, remove e cria, para a camada de rascunho mostrar as três marcas.
    if (pedido.startsWith('Reorganize')) {
      const reorganizar = { summary: 'Faturamento vira receita bruta; pedidos sai do topo; meta do mês num medidor', ops: [
        { op: 'updateWidget', id: 'kpi-faturamento', set: { 'props.title': 'Receita bruta' } },
        { op: 'removeWidget', id: 'kpi-pedidos' },
        { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, props: { title: 'Meta do mês' },
          placement: { lg: { x: 0, y: 46, w: 6, h: 7 } },
          data: { dataset: 'metas.supervisor', params: { periodo: '{{periodo}}' }, mapping: { value: 'realizado', target: 'meta' } } } },
      ] };
      return sse([['text', { delta: 'Troquei o título do faturamento, tirei os pedidos do topo e trouxe o atingimento da meta para um medidor. ' }],
        ['tool', { name: 'proposePatch', status: 'started' }], ['tool', { name: 'proposePatch', status: 'finished' }],
        ['draft', { draftId: 'r2', summary: reorganizar.summary, patch: reorganizar }],
        ['done', { tokens: 1800, toolCalls: 3 }]]);
    }
    const patch = { summary: 'Medidor da meta do mês', ops: [
      { op: 'addWidget', widget: { id: 'novo-1', type: 'gauge', typeVersion: 1, props: { title: 'Meta do mês' },
        placement: { lg: { x: 0, y: 46, w: 6, h: 7 } },
        data: { dataset: 'metas.supervisor', params: { periodo: '{{periodo}}' }, mapping: { value: 'realizado', target: 'meta' } } } },
    ] };
    const eventos: [string, unknown][] = [
      ['text', { delta: 'Encontrei o dataset metas.supervisor. ' }],
      ['tool', { name: 'proposePatch', status: 'started' }],
      ['tool', { name: 'proposePatch', status: 'finished' }],
      ['draft', { draftId: 'r1', summary: patch.summary, patch }],
      ['text', { delta: 'Proponho um medidor com o atingimento da meta.' }],
      ['done', { tokens: 1200, toolCalls: 2 }],
    ];
    const corpo = eventos.map(([nome, dado]) => `event:${nome}\ndata:${JSON.stringify(dado)}\n\n`).join('');
    return new Response(corpo, { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
  }
  if (url.endsWith('/decision')) {
    const corpo = JSON.parse(String(init?.body));
    (window as unknown as { decisoes: unknown[] }).decisoes.push(corpo);
    return json(200, { draftId: 'r1', summary: 'Medidor da meta do mês', patch: { summary: 'x', ops: [] }, decision: corpo.decision,
      createdAt: 'x', decidedAt: 'x' });
  }
  return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json');
}

const fetchEditor: typeof fetch = async (input, init) => {
  const url = String(input);
  const metodo = init?.method ?? 'GET';
  if (url.endsWith('/settings/effective')) return json(200, { 'editor.autosave': '300ms', 'editor.undo-steps': 100, 'assistant.enabled': true, 'blueprint.enabled': true });
  // Assistente (add-design-assistant, 5.4): sessão nova, uma resposta roteirizada em SSE com um rascunho, decisões
  // guardadas para o teste conferir.
  if (url.includes('/assistant/')) return assistenteFalso(url, metodo, init);
  if (url.endsWith('/dashboards/fase-1')) {
    if (metodo === 'PUT') {
      (window as unknown as { gravacoes: string[] }).gravacoes.push(String((init?.headers as Record<string, string>)['If-Match']));
      documento = JSON.parse(String(init?.body));
      (window as unknown as { documento: unknown }).documento = documento;
      revisao++;
    }
    return json(200, { id: 'fase-1', name: (documento as { name: string }).name, revision: `r${revisao}`, document: documento, activeReleaseId: null });
  }
  // Catálogo de datasets do protótipo (aba Dados e aba Datasets).
  if (url.endsWith('/datasets') && metodo === 'GET') return json(200, datasetsDoPrototipo);
  // Publicação, sem TargetDirectory no hospedeiro: destinos vazios, o autor digita.
  if (url.includes('/release-targets?')) return json(200, []);
  if (metodo === 'GET' && url.endsWith('/dashboards/fase-1/versions')) return json(200, []);
  if (metodo === 'GET' && url.endsWith('/dashboards/fase-1/releases')) return json(200, publicadas);
  if (url.endsWith('/dashboards/fase-1/releases') && metodo === 'POST') {
    (window as unknown as { publicacoes: unknown[] }).publicacoes.push(JSON.parse(String(init?.body)));
    const n = publicadas.length + 1;
    const r = { id: `r${n}`, dashboardId: 'fase-1', number: n, datasets: [], targets: [], publishedAt: '2026-11-30T10:00:00Z', publishedBy: 'e2e' };
    publicadas.push(r);
    return json(201, { ...r, document: documento });
  }
  // Links de exibição (ADR-024), em memória. O token é sempre "demo", o que a página /exibicao aceita.
  const links = /\/dashboards\/fase-1\/releases\/(\w+)\/display-links(?:\/(\w+))?$/.exec(url);
  if (links) {
    const daPublicacao = linksDeExibicao.filter((l) => l.releaseId === links[1]);
    if (metodo === 'GET') return json(200, daPublicacao);
    if (metodo === 'DELETE') {
      const l = linksDeExibicao.find((x) => x.id === links[2]);
      if (l) { l.status = 'REVOKED'; l.revokedAt = new Date().toISOString(); }
      return new Response(null, { status: 204 });
    }
    const corpo = JSON.parse(String(init?.body)) as { name: string; validityDays: number; attributes?: Record<string, unknown> };
    if (!(corpo.validityDays >= 1 && corpo.validityDays <= 90)) {
      return json(400, { code: 'display.link.validity', status: 400, detail: 'A validade do link precisa ser de 1 a 90 dias.', max: 90 }, 'application/problem+json');
    }
    const agora = new Date();
    const l = { id: `l${linksDeExibicao.length + 1}`, dashboardId: 'fase-1', releaseId: links[1]!, name: corpo.name, attributes: corpo.attributes ?? {},
      expiresAt: new Date(agora.getTime() + corpo.validityDays * 86_400_000).toISOString(), createdAt: agora.toISOString(), createdBy: 'e2e',
      revokedAt: null as string | null, lastUsedAt: null, status: 'ACTIVE' };
    linksDeExibicao.unshift(l);
    return json(201, { ...l, token: 'demo' });
  }
  // Popup de outro painel por slot (blueprint): um painel pequeno, só com o cartão de pedidos.
  if (metodo === 'GET' && url.includes('/releases?slot=detalhe.vendedor')) {
    const detalhe = { ...painel, name: 'Detalhe do vendedor', widgets: painel.widgets.filter((w) => w.id === 'kpi-pedidos') };
    return json(200, { id: 'r-detalhe', dashboardId: 'detalhe', number: 1, datasets: [], targets: [], publishedAt: '2026-11-30T10:00:00Z', publishedBy: 'e2e', document: detalhe });
  }
  // /data do rascunho: os mesmos dados falsos do protótipo.
  return dadosFalsos(input, init);
};

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets} fetch={fetchEditor}>
        <DashboardEditor dashboardId="fase-1" displayUrl={(t) => `${location.origin}/exibicao/index.html#t=${t}`} />
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
