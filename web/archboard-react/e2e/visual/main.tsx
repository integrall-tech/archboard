// Página do teste visual (tarefa 6.1): uma amostra de cada widget do catálogo, no tema `?tema=`.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider, useMantineTheme } from '@mantine/core';
import '@mantine/core/styles.css';
import { ArchBoardProvider, WidgetFrame, builtinWidgets, resolveTheme, type WidgetData } from '../../src';
import { AMOSTRAS } from './amostras';

const esquema = new URLSearchParams(location.search).get('tema') === 'dark' ? 'dark' : 'light';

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
      <ArchBoardProvider baseUrl="/api" widgets={builtinWidgets}>
        <Amostras />
      </ArchBoardProvider>
    </MantineProvider>
  </StrictMode>,
);
