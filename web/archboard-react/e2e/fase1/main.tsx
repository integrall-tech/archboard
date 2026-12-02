// Aplicação React de exemplo do pacote add-viewer-and-widgets: o painel fixo da fase 1 com os widgets
// do catálogo e os dados falsos do protótipo. `?tema=dark` ou `?tema=light` força o esquema.
import { StrictMode, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardViewer, builtinWidgets } from '../../src';
import { fetchFalso } from './servidor';

const tema = new URLSearchParams(location.search).get('tema');
const esquema = tema === 'dark' || tema === 'light' ? tema : undefined;
// `?painel=estruturas` mostra o mesmo conteúdo em abas, contêiner e carrossel.
// `?painel=telao` mostra o painel em canvas livre (add-free-canvas).
// `?painel=ao-vivo` mostra o contador "Pedidos hoje" em tempo real (add-http-and-stream-datasets).
const pedido = new URLSearchParams(location.search).get('painel');
const publicacao = pedido === 'estruturas' || pedido === 'telao' || pedido === 'ao-vivo' ? pedido : 'fase-1';

function Exemplo() {
  // Último evento dos widgets, para os testes conferirem (sem texto na tela).
  const [evento, setEvento] = useState('');
  return (
    <MantineProvider forceColorScheme={esquema}>
      <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets} fetch={fetchFalso}>
        <DashboardViewer releaseId={publicacao} onEvent={(id, nome, dados) => setEvento(JSON.stringify({ id, nome, dados }))} />
      </ArchBoardProvider>
      <output data-testid="ultimo-evento" hidden>{evento}</output>
    </MantineProvider>
  );
}

createRoot(document.getElementById('raiz')!).render(<StrictMode><Exemplo /></StrictMode>);
