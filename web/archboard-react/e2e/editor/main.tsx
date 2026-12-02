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
let documento: unknown = pedido === 'estruturas' ? estruturas : pedido === 'telao' ? telao : pedido === 'carga' ? carga() : painel;
let revisao = 1;
const publicadas: { id: string; number: number }[] = [];
const linksDeExibicao: { id: string; releaseId: string; status: string; revokedAt: string | null }[] = [];
const json = (status: number, body: unknown, type = 'application/json') =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
// Para os testes: quantas gravações chegaram e com que If-Match.
(window as unknown as { gravacoes: string[] }).gravacoes = [];
(window as unknown as { publicacoes: unknown[] }).publicacoes = [];

const fetchEditor: typeof fetch = async (input, init) => {
  const url = String(input);
  const metodo = init?.method ?? 'GET';
  if (url.endsWith('/settings/effective')) return json(200, { 'editor.autosave': '300ms', 'editor.undo-steps': 100, 'assistant.enabled': true, 'blueprint.enabled': true });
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
