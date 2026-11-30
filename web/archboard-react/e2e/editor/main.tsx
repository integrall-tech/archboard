// Página de teste do DashboardEditor: o painel da fase 1 como rascunho, num servidor falso que guarda
// as gravações em memória e conta a revisão. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardEditor, builtinWidgets } from '../../src';
import { fetchFalso as dadosFalsos } from '../fase1/servidor';
import painel from '../fase1/painel.json';
import estruturas from '../fase1/estruturas.json';

// `?painel=estruturas`: o rascunho com abas, contêiner e carrossel.
let documento: unknown = new URLSearchParams(location.search).get('painel') === 'estruturas' ? estruturas : painel;
let revisao = 1;
const json = (status: number, body: unknown, type = 'application/json') =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
// Para os testes: quantas gravações chegaram e com que If-Match.
(window as unknown as { gravacoes: string[] }).gravacoes = [];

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
  // /data do rascunho: os mesmos dados falsos do protótipo.
  return dadosFalsos(input, init);
};

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets} fetch={fetchEditor}>
        <DashboardEditor dashboardId="fase-1" />
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
