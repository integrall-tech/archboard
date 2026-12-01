// Página de teste das telas de apoio (grupo 7 do add-grid-designer), num servidor falso em memória com os
// dados do protótipo (`prototype/fixtures.json`). `?tela=paineis` escolhe a tela. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardList, DatasetCatalog, TenantSettings } from '../../src';
import fixtures from '../../../../prototype/fixtures.json';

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
// Datasets do protótipo no formato da API (só os tipos que o núcleo executa).
const papel: Record<string, string> = { medida: 'measure', 'dimensão': 'dimension', tempo: 'time' };
const datasets = fixtures.datasets.map((d) => {
  const params = d.params.map((p) => {
    const [, name, type, req] = /^(\S+) \((\w+)(, obrigatório)?\)$/.exec(p)!;
    return { name: name!, type: type!, required: !!req };
  });
  const output = d.saida.map((s) => { const [field, role, unit] = s.split(' · '); return { field: field!, role: papel[role!] ?? null, unit: unit ?? null }; });
  const document = { key: d.chave, name: d.nome, type: d.tipo, connection: d.tipo === 'sql' ? 'erp-leitura' : undefined,
    scope: { tenant: 'required', user: 'by-attribute', attribute: 'vendedorId' }, params, output,
    definition: d.tipo === 'sql' ? { sql: 'select 1' } : d.tipo === 'provider' ? { provider: d.chave } : {}, cache: { ttlSeconds: d.cache === '15 min' ? 900 : 300 }, limits: { maxRows: 500, timeoutSeconds: 10 } };
  return { key: d.chave, name: d.nome, type: d.tipo, origin: 'TENANT', tenantRule: 'required', byAttribute: true, attribute: 'vendedorId', params, output, document };
});
const conexoes = [{ key: 'erp-leitura', type: 'sql', jdbcUrl: 'jdbc:postgresql://erp/aurora', username: 'leitor', hasSecret: true, dialect: 'POSTGRESQL', updatedAt: '2026-11-20T10:00:00-03:00', updatedBy: 'Marina Reis' }];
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
        {tela === 'paineis' && <DashboardList onOpen={(id) => abertos.push(id)} />}
        {tela === 'datasets' && <DatasetCatalog />}
        {tela === 'parametros' && <TenantSettings />}
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
