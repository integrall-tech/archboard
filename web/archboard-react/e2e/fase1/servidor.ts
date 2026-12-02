// Servidor falso da aplicação de exemplo (painel fixo da fase 1): responde à API do ArchBoard com os
// dados falsos do protótipo (prototype/fixtures.json, contrato de telas). Não entra no pacote.
import fixtures from '../../../../prototype/fixtures.json';
import painel from './painel.json';
import estruturas from './estruturas.json';
import telao from './telao.json';
import aoVivo from './ao-vivo.json';

type Linha = Record<string, unknown>;

const fatorDe = (params: Record<string, unknown>) => fixtures.filiais.find((f) => f.id === params.filial)?.fator ?? 1;
// Valor anterior a partir da variação do protótipo: em % ou, para percentual, em pontos.
const anterior = (valor: number, variacao: number, pontos: boolean) => (pontos ? valor - variacao : valor / (1 + variacao / 100));

function linhas(dataset: string, params: Record<string, unknown>): { fields: { field: string; unit?: string }[]; rows: Linha[] } {
  const f = fatorDe(params);
  const k = fixtures.kpis;
  switch (dataset) {
    case 'vendas.total':
      return {
        fields: [{ field: 'total', unit: 'BRL' }, { field: 'totalAnterior', unit: 'BRL' }, { field: 'pedidos' }, { field: 'pedidosAnterior' },
          { field: 'ticket', unit: 'BRL' }, { field: 'ticketAnterior', unit: 'BRL' }, { field: 'positivacao', unit: '%' }, { field: 'positivacaoAnterior', unit: '%' }],
        rows: [{
          total: k.faturamento.valor * f, totalAnterior: anterior(k.faturamento.valor * f, k.faturamento.variacao, false),
          pedidos: Math.round(k.pedidos.valor * f), pedidosAnterior: anterior(Math.round(k.pedidos.valor * f), k.pedidos.variacao, false),
          ticket: k.ticket.valor, ticketAnterior: anterior(k.ticket.valor, k.ticket.variacao, false),
          positivacao: k.positivacao.valor, positivacaoAnterior: anterior(k.positivacao.valor, k.positivacao.variacao, true),
        }],
      };
    case 'vendas.por-dia':
      return { fields: [{ field: 'dia' }, { field: 'valor', unit: 'BRL' }], rows: fixtures.porDia.map((d) => ({ dia: d.dia, valor: d.valor * f })) };
    case 'vendas.por-familia':
      return { fields: [{ field: 'familia' }, { field: 'valor', unit: 'BRL' }], rows: fixtures.porFamilia.map((d) => ({ familia: d.familia, valor: d.valor * f })) };
    case 'vendas.por-vendedor':
      return { fields: [{ field: 'vendedor' }, { field: 'total', unit: 'BRL' }], rows: fixtures.ranking.map((d) => ({ vendedor: d.vendedor, total: d.total * f })) };
    case 'metas.supervisor':
      return { fields: [{ field: 'supervisor' }, { field: 'realizado', unit: 'BRL' }, { field: 'meta', unit: 'BRL' }], rows: fixtures.metas.map((d) => ({ ...d })) };
    default:
      return { fields: [], rows: [] };
  }
}

const json = (status: number, body: unknown, type = 'application/json') =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });

/** fetch do ArchBoardProvider: publicação da fase 1 e dados dos datasets. */
export const fetchFalso: typeof fetch = async (input, init) => {
  const url = String(input);
  // Exibição por link (ADR-024): o token só no cabeçalho. "demo" mostra o telão; "revogado", acesso encerrado.
  if (url.includes('/display/')) {
    const auth = new Headers(init?.headers).get('Authorization') ?? '';
    if (auth === 'Display revogado') {
      return json(401, { code: 'display.link.revoked', status: 401, title: 'Acesso encerrado', detail: 'Este link de exibição foi revogado.' },
        'application/problem+json');
    }
    if (auth !== 'Display demo') {
      return json(401, { code: 'display.link.invalid', status: 401, title: 'Link de exibição inválido',
        detail: 'O link de exibição não existe ou está incompleto.' }, 'application/problem+json');
    }
    if (url.endsWith('/display/release')) {
      return json(200, { id: telao.id, dashboardId: telao.id, number: 1, datasets: [], targets: [], publishedAt: '2026-11-30T09:00:00Z',
        publishedBy: 'exemplo', document: telao });
    }
  }
  // Duas publicações: o painel da fase 1 e o mesmo conteúdo em abas, contêiner e carrossel.
  const doc = url.endsWith('/releases/fase-1') ? painel : url.endsWith('/releases/estruturas') ? estruturas
    : url.endsWith('/releases/telao') ? telao : url.endsWith('/releases/ao-vivo') ? aoVivo : null;
  if (doc) {
    return json(200, { id: doc.id, dashboardId: doc.id, number: 1, datasets: [], targets: [], publishedAt: '2026-11-30T09:00:00Z', publishedBy: 'exemplo', document: doc });
  }
  // Parâmetros do visualizador: exportar só com `?exportar=1`, para não mudar as telas comparadas no teste visual.
  if (url.endsWith('/settings/viewer')) {
    return json(200, { 'export.image.enabled': new URLSearchParams(location.search).get('exportar') === '1', 'mobile.offline-cache': true });
  }
  // Tempo real (ADR-011): /data recusa o dataset stream, e o canal soma pedidos a cada segundo, a partir dos
  // 3412 do protótipo. Nada do broker aparece: o navegador só vê o canal do servidor.
  if (url.endsWith('/data') && String(init?.body ?? '').includes('"pedidos.ao-vivo"')) {
    return json(400, { code: 'dataset.stream.wrong-type', status: 400, detail: 'Dataset de tempo real.' }, 'application/problem+json');
  }
  if (url.includes('/streams/pedidos.ao-vivo')) return canalAoVivo(init?.signal ?? undefined);
  if (url.endsWith('/data')) { // também /display/data
    const corpo = JSON.parse(String(init?.body ?? '{}')) as { dataset: string; params?: Record<string, unknown> };
    const { fields, rows } = linhas(corpo.dataset, corpo.params ?? {});
    return json(200, { fields, rows, meta: { cached: false, truncated: false, generatedAt: new Date().toISOString() } });
  }
  return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json');
};

/** Canal SSE falso do dataset pedidos.ao-vivo: estado inicial e um pedido novo por segundo. */
function canalAoVivo(signal?: AbortSignal): Response {
  const enc = new TextEncoder();
  let total = 3412;
  let id = 0;
  let timer: ReturnType<typeof setInterval> | undefined;
  const corpo = new ReadableStream<Uint8Array>({
    start(c) {
      const dados = () => {
        id++;
        c.enqueue(enc.encode(`id:${id}\nevent:data\ndata:${JSON.stringify({ mode: 'replace', window: 1, reset: true,
          rows: [{ pedidos: total, hora: new Date().toISOString() }], sampled: false })}\n\n`));
      };
      c.enqueue(enc.encode('event:status\ndata:{"state":"connected"}\n\n'));
      dados();
      timer = setInterval(() => { total += 1 + (id % 3); dados(); }, 1000);
      signal?.addEventListener('abort', () => { clearInterval(timer); try { c.close(); } catch { /* já fechado */ } });
    },
    cancel() { clearInterval(timer); },
  });
  return new Response(corpo, { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
}
