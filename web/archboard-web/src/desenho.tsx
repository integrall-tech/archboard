// Página de desenho do envio agendado (ADR-031): o Chromium do servidor abre esta página com o tíquete no fragmento
// (#ticket=...), sem login, e captura o painel quando ele marca data-archboard-snapshot. É o endereço que vai em
// archboard.render.page-url.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardSnapshot } from '@archbase/archboard-react';
import { MENSAGENS, idiomaDoNavegador } from './mensagens';

async function iniciar() {
  const cfg = await (await fetch('/config.json')).json() as { apiBaseUrl: string };
  createRoot(document.getElementById('raiz')!).render(
    <StrictMode>
      <MantineProvider forceColorScheme="light">
        <ArchBoardProvider baseUrl={cfg.apiBaseUrl} locale={idiomaDoNavegador()} messages={MENSAGENS}>
          <DashboardSnapshot />
        </ArchBoardProvider>
      </MantineProvider>
    </StrictMode>,
  );
}
void iniciar();
