// Página de teste das telas de apoio (grupo 7 do add-grid-designer), num servidor falso em memória com os
// dados do protótipo (`prototype/fixtures.json`). `?tela=paineis` escolhe a tela. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardList, DatasetCatalog, TemplateGallery, TenantSettings, UserRoles } from '../../src';
import fixtures from '../../../../prototype/fixtures.json';
// Miniaturas dos templates: capturas das telas do README.
import miniaturaGrade from '../../../../docs/telas/editor-grade.png?url';
import miniaturaTelao from '../../../../docs/telas/telao-ao-vivo.png?url';
import { datasetsDoPrototipo } from '../datasets-prototipo';

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

// Painéis do protótipo no formato de GET /dashboards (alterado: dd/mm/aaaa hh:mm em Brasília).
const quando = (s: string) => { const [d, m, a, h, min] = s.split(/[/ :]/); return `${a}-${m}-${d}T${h}:${min}:00-03:00`; };
let paineis = fixtures.paineis.map((p, i) => {
  const [papel, slot] = p.destino.split(' · ');
  return {
    id: `p${i + 1}`, name: p.nome, updatedAt: quando(p.alterado), updatedBy: p.autor,
    activeReleaseId: p.estado.startsWith('Publicado') ? `r${i + 1}` : null,
    activeReleaseNumber: /· v(\d+)$/.test(p.estado) ? Number(/· v(\d+)$/.exec(p.estado)![1]) : null,
    layoutMode: p.modo === 'Grade' ? 'grid' : 'canvas',
    targets: slot ? [{ slot, role: papel!, userId: null }] : [],
  };
});
const datasets = datasetsDoPrototipo;
// Conexões do protótipo no formato de GET /connections: o segredo nunca vem, só hasSecret.
const conexoes = fixtures.conexoes.map((c) => ({
  key: c.chave, kind: c.tipo, url: c.endereco, username: c.usuario === '—' ? null : c.usuario,
  secretName: c.tipo === 'http' || c.tipo === 'websocket' ? 'Authorization' : null, hasSecret: c.segredo,
  dialect: c.tipo === 'jdbc' ? 'POSTGRESQL' : null, updatedAt: '2026-11-20T10:00:00-03:00', updatedBy: 'Marina Reis',
}));
// Conexão do assistente de IA (add-design-assistant, ADR-026, adendo), além das do protótipo.
conexoes.push({ key: 'ia.openrouter', kind: 'llm', url: 'https://openrouter.ai/api/v1', username: null, secretName: null, hasSecret: true,
  dialect: null, updatedAt: '2026-12-03T18:00:00-03:00', updatedBy: 'Marina Reis' });
// Parâmetros do protótipo no formato de GET /settings (valores de lista e booleano em texto JSON).
const grupos: Record<string, string> = { Dados: 'dados', 'Editor e layout': 'editor', 'Interações e IA': 'interacoes', 'Publicação': 'publicacao' };
const parametros = fixtures.parametros.flatMap((g) => g.itens.map((i) => {
  const lista = i.tipo === 'opcao' && i.chave === 'layout.modes-enabled';
  const tipo = i.tipo === 'booleano' ? 'BOOLEAN' : i.tipo === 'numero' ? 'INTEGER' : lista ? 'LIST' : 'ENUM';
  const valor = (v: unknown) => (tipo === 'BOOLEAN' ? JSON.stringify(v) : lista ? JSON.stringify(String(v).split(', ')) : v);
  const limite = 'limite' in i && typeof i.limite === 'string' ? /(teto|piso)[^:]*: ([\d.]+)/.exec(i.limite) : null;
  return {
    key: i.chave, group: grupos[g.grupo] ?? g.grupo, type: tipo, defaultValue: valor(i.padrao), minimum: tipo === 'INTEGER' ? 1 : null,
    allowed: lista ? ['canvas', 'grid'] : 'opcoes' in i && Array.isArray(i.opcoes) ? i.opcoes : [],
    limit: limite ? Number(limite[2]!.replace('.', '')) : null, limitKey: null, limitKind: limite ? (limite[1] === 'teto' ? 'CEILING' : 'FLOOR') : null,
    value: valor(i.valor), origin: i.valor === i.padrao ? 'CATALOG' : 'TENANT',
  };
}));
// Parâmetros do assistente de IA (RFC-005), além dos do protótipo.
const ia = (key: string, type: string, defaultValue: unknown, value: unknown, minimum: number | null = null) => ({
  key, group: 'interacoes', type, defaultValue, minimum, allowed: [], limit: null, limitKey: null, limitKind: null, value,
  origin: value === defaultValue ? 'CATALOG' : 'TENANT' });
parametros.push(
  ia('assistant.connection', 'TEXT', null, 'ia.openrouter'),
  ia('assistant.model', 'TEXT', null, 'anthropic/claude-haiku-5.5'),
  ia('assistant.max-tokens-per-message', 'INTEGER', 20000, 20000, 1),
  ia('assistant.max-tool-calls', 'INTEGER', 12, 12, 1),
  ia('assistant.max-sample-rows', 'INTEGER', 5, 5, 1),
);
// Templates do protótipo: "faltam" vira chaves de dataset ausentes.
const templates = fixtures.templates.map((t, i) => {
  const ausentes = Array.from({ length: t.faltam }, (_, n) => `ausente.${i + 1}.${n + 1}`);
  return { id: i === 0 ? 'product:gestor-comercial' : `t${i + 1}`, source: i === 0 ? 'product' : 'tenant', name: t.nome, category: null,
    mode: t.modo === 'Grade' ? 'grid' : 'canvas', widgetCount: t.widgets, datasets: ['vendas.total', ...ausentes], missingDatasets: ausentes,
    thumbnail: true };
});

// Relatório de pacote do protótipo (fixtures.pacote).
const pacote = fixtures.pacote;
const relatorioDoPacote = {
  formatVersion: 1, editorVersion: '0.7.0', exportedAt: '2026-12-04T10:00:00Z',
  dashboards: [
    ...pacote.novos.map((nome, i) => ({ id: `novo-${i + 1}`, name: nome, schemaVersion: 1, status: 'new', existingName: null })),
    ...pacote.conflitos.map((nome, i) => ({ id: `conflito-${i + 1}`, name: nome, schemaVersion: 1, status: 'conflict', existingName: nome })),
  ],
  datasets: [], missingDatasets: pacote.datasetsAusentes, assets: [], migrations: pacote.migracoes,
};
const importacoes: string[] = [];
(window as unknown as { importacoes: string[] }).importacoes = importacoes;

const gravados: unknown[] = [];
(window as unknown as { gravados: unknown[] }).gravados = gravados;
const abertos: string[] = [];
(window as unknown as { abertos: string[] }).abertos = abertos;

const fetchTelas: typeof fetch = async (input, init) => {
  const url = String(input);
  const metodo = init?.method ?? 'GET';
  if (url.endsWith('/settings/effective')) return json(200, { 'layout.modes-enabled': ['grid', 'canvas'], 'layout.grid.columns': 24 });
  if (url.endsWith('/dashboards') && metodo === 'GET') return json(200, paineis);
  if (url.endsWith('/dashboards') && metodo === 'POST') {
    const doc = JSON.parse(String(init?.body));
    paineis = [...paineis, { id: 'novo', name: doc.name, updatedAt: new Date().toISOString(), updatedBy: 'e2e', activeReleaseId: null, activeReleaseNumber: null, layoutMode: 'grid', targets: [] }];
    return json(201, { id: 'novo', name: doc.name, revision: 'r1', document: doc });
  }
  if (url.endsWith('/settings') && metodo === 'GET') return json(200, parametros);
  if (url.includes('/settings/') && metodo === 'PUT') {
    const key = decodeURIComponent(url.split('/settings/')[1]!);
    const v = JSON.parse(String(init?.body)).value;
    gravados.push({ key, value: v });
    return json(200, { ...parametros.find((x) => x.key === key), value: typeof v === 'string' || typeof v === 'number' ? v : JSON.stringify(v), origin: 'TENANT' });
  }
  if (url.endsWith('/me')) {
    return json(200, { tenantId: 'distribuidora-norte', userId: 'ana.souza', roles: ['DASH_AUTHOR', 'DASH_PUBLISHER'], unrecognizedRoles: ['erp-vendas'],
      attributes: { filial: 'Londrina' }, recognizedRoles: ['DASH_VIEWER', 'DASH_AUTHOR', 'DASH_PUBLISHER', 'DATASET_ADMIN', 'DASH_ADMIN', 'PLATFORM_ADMIN'] });
  }
  if (url.endsWith('/thumbnail')) {
    const t = templates.find((x) => url.includes(`/templates/${encodeURIComponent(x.id)}/`));
    return fetch(t?.mode === 'canvas' ? miniaturaTelao : miniaturaGrade);
  }
  if (url.endsWith('/templates') && metodo === 'GET') return json(200, templates);
  if (url.endsWith('/packages/analyze')) return json(200, relatorioDoPacote);
  if (url.includes('/packages/import')) {
    importacoes.push(url.slice(url.indexOf('/packages/import')));
    return json(200, { created: ['novo-1'], replaced: [], copies: { 'conflito-1': 'copia-1' }, skipped: [], datasetsCreated: [], assetsCreated: [], renamedAssets: {} });
  }
  if (url.endsWith('/apply') && metodo === 'POST') {
    const t = templates.find((x) => url.includes(`/templates/${encodeURIComponent(x.id)}/`))!;
    return json(201, { dashboard: { id: 'do-template', name: t.name, revision: 'r1' }, presentDatasets: ['vendas.total'], missingDatasets: t.missingDatasets });
  }
  if (url.endsWith('/datasets') && metodo === 'GET') return json(200, datasets);
  if (url.endsWith('/connections') && metodo === 'GET') return json(200, conexoes);
  if (metodo === 'PUT') {
    const corpo = JSON.parse(String(init?.body));
    gravados.push(corpo);
    if (url.includes('/connections/')) return json(200, { ...conexoes[0], ...corpo, password: undefined });
    return json(200, { ...datasets[0], key: corpo.key, name: corpo.name, document: corpo });
  }
  return json(404, { code: 'resource.not-found', status: 404 });
};

const tela = new URLSearchParams(location.search).get('tela') ?? 'paineis';

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api/archboard/v1" fetch={fetchTelas}>
        {tela === 'paineis' && <DashboardList onOpen={(id) => abertos.push(id)} onTemplates={() => abertos.push('templates')} />}
        {tela === 'templates' && <TemplateGallery onOpen={(id) => abertos.push(id)} />}
        {tela === 'usuarios' && <UserRoles />}
        {tela === 'datasets' && <DatasetCatalog />}
        {tela === 'parametros' && <TenantSettings />}
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
