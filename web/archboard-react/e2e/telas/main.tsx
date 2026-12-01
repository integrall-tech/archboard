// Página de teste das telas de apoio (grupo 7 do add-grid-designer), num servidor falso em memória com os
// dados do protótipo (`prototype/fixtures.json`). `?tela=paineis` escolhe a tela. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardList } from '../../src';

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

let paineis = [
  { id: 'vendas', name: 'Vendas do mês', updatedAt: '2026-11-28T17:42:00-03:00', updatedBy: 'Marina Reis', activeReleaseId: 'r3', layoutMode: 'grid',
    targets: [{ slot: 'home.gestor', role: 'Gestor comercial', userId: null }] },
  { id: 'telao', name: 'Telão da sala de vendas', updatedAt: '2026-11-27T10:05:00-03:00', updatedBy: 'Marina Reis', activeReleaseId: 'r1', layoutMode: 'canvas', targets: [] },
  { id: 'carteira', name: 'Carteira do vendedor', updatedAt: '2026-11-26T15:20:00-03:00', updatedBy: 'Otávio Pires', activeReleaseId: null, layoutMode: 'grid', targets: [] },
];
const abertos: string[] = [];
(window as unknown as { abertos: string[] }).abertos = abertos;

const fetchTelas: typeof fetch = async (input, init) => {
  const url = String(input);
  const metodo = init?.method ?? 'GET';
  if (url.endsWith('/settings/effective')) return json(200, { 'layout.modes-enabled': ['grid', 'canvas'], 'layout.grid.columns': 24 });
  if (url.endsWith('/dashboards') && metodo === 'GET') return json(200, paineis);
  if (url.endsWith('/dashboards') && metodo === 'POST') {
    const doc = JSON.parse(String(init?.body));
    paineis = [...paineis, { id: 'novo', name: doc.name, updatedAt: new Date().toISOString(), updatedBy: 'e2e', activeReleaseId: null, layoutMode: 'grid', targets: [] }];
    return json(201, { id: 'novo', name: doc.name, revision: 'r1', document: doc });
  }
  return json(404, { code: 'resource.not-found', status: 404 });
};

const tela = new URLSearchParams(location.search).get('tela') ?? 'paineis';

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api/archboard/v1" fetch={fetchTelas}>
        {tela === 'paineis' && <DashboardList onOpen={(id) => abertos.push(id)} />}
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
