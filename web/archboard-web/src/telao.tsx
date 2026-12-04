// Telão por link (ADR-024): o token vem no fragmento (#t=...), e a página não passa pelo login OIDC.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardDisplay } from '@archbase/archboard-react';
import { MENSAGENS, idiomaDoNavegador } from './mensagens';

async function iniciar() {
  const cfg = await (await fetch('/config.json')).json() as { apiBaseUrl: string };
  createRoot(document.getElementById('raiz')!).render(
    <StrictMode>
      <MantineProvider forceColorScheme="dark">
        <ArchBoardProvider baseUrl={cfg.apiBaseUrl} locale={idiomaDoNavegador()} messages={MENSAGENS}>
          <DashboardDisplay />
        </ArchBoardProvider>
      </MantineProvider>
    </StrictMode>,
  );
}
void iniciar();
