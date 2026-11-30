// Spike da tarefa 1.2 (ADR-010): react-grid-layout 2.3.0 com React 19 e Mantine 9, em StrictMode,
// num navegador. A grade usa os breakpoints e as 24 colunas do painel (ADR-004). Página só de teste.
import { StrictMode, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider, Card, Text, Button } from '@mantine/core';
import { Responsive, useContainerWidth, getBreakpointFromWidth, type Layout } from 'react-grid-layout';
import '@mantine/core/styles.css';
import 'react-grid-layout/css/styles.css';
import 'react-resizable/css/styles.css';

const breakpoints = { lg: 1200, md: 996, sm: 768, xs: 480, xxs: 0 };
const cols = { lg: 24, md: 24, sm: 24, xs: 24, xxs: 1 };
const lg: Layout = [
  { i: 'w1', x: 0, y: 0, w: 6, h: 6 },
  { i: 'w2', x: 6, y: 0, w: 6, h: 6 },
  { i: 'w3', x: 12, y: 0, w: 12, h: 10 },
];

declare global {
  interface Window { __layouts: unknown[]; __cliques: number }
}
window.__layouts = [];
window.__cliques = 0;

function Grade() {
  const { width, containerRef, mounted } = useContainerWidth();
  const [layouts, setLayouts] = useState<Record<string, Layout>>({ lg });
  return (
    <div ref={containerRef} data-testid="grade" data-breakpoint={mounted ? getBreakpointFromWidth(breakpoints, width) : ''}>
      {mounted && (
        <Responsive
          width={width}
          layouts={layouts}
          breakpoints={breakpoints}
          cols={cols}
          rowHeight={16}
          margin={[8, 8]}
          dragConfig={{ cancel: 'button' }}
          onLayoutChange={(atual, todos) => {
            window.__layouts.push(atual);
            setLayouts(todos as Record<string, Layout>);
          }}
        >
          {lg.map((item) => (
            <div key={item.i} data-testid={`widget-${item.i}`}>
              <Card withBorder h="100%">
                <Text>{item.i}</Text>
                <Button size="xs" onClick={() => { window.__cliques++; }}>+</Button>
              </Card>
            </div>
          ))}
        </Responsive>
      )}
    </div>
  );
}

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider><Grade /></MantineProvider>
  </StrictMode>,
);
