// Página do teste visual (tarefa 6.1): uma amostra de cada widget do catálogo, no tema `?tema=`.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider, useMantineTheme } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, WidgetFrame, builtinWidgets, resolveTheme, type WidgetData } from '../../src';
import { AMOSTRAS } from './amostras';

const esquema = new URLSearchParams(location.search).get('tema') === 'dark' ? 'dark' : 'light';

/** Imagem da amostra do widget `image`: formas e gradiente, sem texto, para não depender de fontes. */
function imagemDeAmostra(): Promise<Blob> {
  const c = document.createElement('canvas');
  c.width = 320; c.height = 200;
  const g = c.getContext('2d')!;
  const fundo = g.createLinearGradient(0, 0, 320, 200);
  fundo.addColorStop(0, '#1c7ed6'); fundo.addColorStop(1, '#0b7285');
  g.fillStyle = fundo; g.fillRect(0, 0, 320, 200);
  g.fillStyle = '#ffd43b'; g.beginPath(); g.arc(250, 60, 30, 0, Math.PI * 2); g.fill();
  g.fillStyle = '#2b8a3e'; g.beginPath(); g.moveTo(0, 200); g.lineTo(110, 90); g.lineTo(220, 200); g.closePath(); g.fill();
  return new Promise((r) => c.toBlob((b) => r(b!), 'image/png'));
}

/** Só o repositório de arquivos e os parâmetros do visualizador (sem origens de iframe) respondem. */
const fetchDeAmostra = (async (input: RequestInfo | URL, init?: RequestInit) => {
  if (String(input).includes('/assets/')) return new Response(await imagemDeAmostra(), { status: 200, headers: { 'Content-Type': 'image/png' } });
  if (String(input).endsWith('/settings/viewer')) return new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } });
  return fetch(input, init);
}) as typeof fetch;

function Amostras() {
  const theme = resolveTheme({ scheme: esquema }, esquema, useMantineTheme());
  return (
    <div data-catalogo={builtinWidgets.length} style={{ display: 'flex', flexWrap: 'wrap', gap: 12, padding: 12, background: theme.tokens.body }}>
      {builtinWidgets.map((d) => {
        const a = AMOSTRAS[d.type];
        if (!a) return <div key={d.type} data-testid={`sem-amostra-${d.type}`} />;
        const data: WidgetData = a.rows
          ? { status: 'ready', fields: a.fields ?? [], rows: a.rows, updatedAt: '2026-11-29T10:00:00Z' }
          : { status: 'none' };
        return (
          <div key={d.type} data-testid={`amostra-${d.type}`}
            style={{ width: 420, height: 280, background: theme.tokens.surface, border: `1px solid ${theme.tokens.border}`, borderRadius: 8, overflow: 'hidden' }}>
            <WidgetFrame widget={{ id: `a-${d.type}`, type: d.type, typeVersion: 1, placement: {}, props: a.props, ...(a.rows ? { data: { dataset: 'amostra', mapping: a.mapping } } : {}) }}
              data={data} theme={theme} />
          </div>
        );
      })}
    </div>
  );
}

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider forceColorScheme={esquema}>
      <ArchBoardProvider baseUrl="/api" widgets={builtinWidgets} fetch={fetchDeAmostra}>
        <Amostras />
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
