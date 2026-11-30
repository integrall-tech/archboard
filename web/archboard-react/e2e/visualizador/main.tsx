// Página de teste do DashboardViewer (tarefas 3.1 a 3.5). A API é simulada pelo Playwright
// (page.route); o widget "linhas" mostra as linhas que recebe. Não entra no pacote.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider, Text } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardViewer, type WidgetDefinition } from '../../src';

const linhas: WidgetDefinition<{ rotulo?: string }> = {
  type: 'linhas', typeVersion: 1, name: { 'pt-BR': 'Linhas' }, category: 'content', icon: 'list',
  defaultSize: { grid: { w: 6, h: 6 }, canvas: { w: 300, h: 200 } }, minSize: { grid: { w: 2, h: 2 }, canvas: { w: 100, h: 60 } },
  defaultProps: {}, platforms: ['web'], actions: [], events: [], configSchema: { tabs: [] }, aiDescription: { 'pt-BR': 'teste' },
  render: ({ props, data, size }) => (
    <div style={{ border: '1px solid #ccc', height: '100%' }}>
      <Text data-testid={`conteudo-${props.rotulo}`}>{props.rotulo}: {data.rows?.map((r) => String(r.v)).join(',')} ({size.width}x{size.height})</Text>
    </div>
  ),
};
const widgets = [linhas];
const params = new URLSearchParams(location.search);

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api/archboard/v1" getToken="tk" widgets={widgets}>
        <DashboardViewer releaseId={params.get('release') ?? 'r1'} />
        {params.has('segundo') && <div data-testid="segundo"><DashboardViewer releaseId={params.get('segundo')!} /></div>}
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
