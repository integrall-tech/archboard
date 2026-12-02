// Exibição de telão pelo link (add-free-canvas, tarefa 5.3): a página pública do hospedeiro com o
// DashboardDisplay. `#t=demo` mostra o telão; `#t=revogado`, o aviso de acesso encerrado.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardDisplay, builtinWidgets } from '../../src';
import { fetchFalso } from '../fase1/servidor';

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider forceColorScheme="dark">
      <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets} fetch={fetchFalso}>
        <DashboardDisplay />
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
