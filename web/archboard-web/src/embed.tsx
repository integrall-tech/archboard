// Página de incorporação por iframe (ADR-027, item 5): o visualizador da publicação do token, sem o login OIDC. O
// servidor só a abre em iframe nas origens de embed.allowed-origins do tenant. O token sai da barra de endereço e fica
// só na memória; vencido, a API responde 401 e o visualizador mostra o aviso.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { Center, MantineProvider, Text } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, DashboardViewer } from '@archbase/archboard-react';
import { MENSAGENS, idiomaDoNavegador } from './mensagens';
import { lerFragmento } from './fragmento';

async function iniciar() {
  const alvo = lerFragmento(window.location.hash);
  window.history.replaceState(null, '', `${window.location.pathname}${window.location.search}`);
  const locale = idiomaDoNavegador();
  const raiz = createRoot(document.getElementById('raiz')!);
  if (!alvo) {
    const m = MENSAGENS[locale] ?? MENSAGENS['pt-BR']!;
    raiz.render(<MantineProvider><Center h="100vh"><Text role="alert">{m['app.embed.sem-token']}</Text></Center></MantineProvider>);
    return;
  }
  const cfg = await (await fetch('/config.json')).json() as { apiBaseUrl: string };
  raiz.render(
    <StrictMode>
      <MantineProvider defaultColorScheme="auto">
        <ArchBoardProvider baseUrl={cfg.apiBaseUrl} getToken={alvo.token} locale={locale} messages={MENSAGENS}>
          <DashboardViewer releaseId={alvo.releaseId} />
        </ArchBoardProvider>
      </MantineProvider>
    </StrictMode>,
  );
}
void iniciar();
