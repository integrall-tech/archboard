// Grade do editor (tarefa 2.1; spec designer, "Montagem por arrastar e soltar"): mostra o layout do
// breakpoint em edição e aceita soltar um tipo da biblioteca, com o tamanho padrão da definição.
import type { ReactNode } from 'react';
import { Responsive, useContainerWidth } from 'react-grid-layout';
import type { DashboardLayout, DashboardWidget } from '../modelo';
import type { WidgetRegistry } from '../registro/registro';
import { buildGrid } from '../visualizador/grade';
import type { DragSource } from './Biblioteca';
import type { EditorBreakpoint } from './store';

interface Props {
  layout: DashboardLayout;
  items: readonly DashboardWidget[];
  breakpoint: EditorBreakpoint;
  renderItem: (w: DashboardWidget) => ReactNode;
  drag: DragSource;
  registry: WidgetRegistry;
  onDropType: (type: string, at: { x: number; y: number }) => void;
}

export function GradeDoEditor({ layout, items, breakpoint, renderItem, drag, registry, onDropType }: Props) {
  // Mede antes de montar, como a grade do visualizador.
  const { width, containerRef, mounted } = useContainerWidth({ measureBeforeMount: true });
  const grid = buildGrid(layout, items);
  const sizeOf = (type: string | null) => {
    const def = type ? registry.get(type) : undefined;
    return def ? { w: def.defaultSize.grid.w, h: def.defaultSize.grid.h } : undefined;
  };
  return (
    <div ref={containerRef} data-testid="editor-grid" data-breakpoint={mounted ? breakpoint : ''} style={{ minHeight: 160 }}>
      {mounted && width > 0 && (
        <Responsive width={width} breakpoint={breakpoint} breakpoints={grid.breakpoints} cols={grid.cols} layouts={grid.layouts}
          rowHeight={grid.rowHeight} margin={[grid.gap, grid.gap]} dragConfig={{ enabled: false }} resizeConfig={{ enabled: false }}
          dropConfig={{
            enabled: true,
            defaultItem: { w: 6, h: 6 },
            // Só aceita tipos da biblioteca, já com o tamanho padrão do tipo arrastado.
            onDragOver: () => sizeOf(drag.type) ?? false,
          }}
          onDrop={(_layout, item, e) => {
            const type = drag.type ?? (e as DragEvent).dataTransfer?.getData('text/plain') ?? null;
            drag.type = null;
            if (item && type && registry.get(type)) onDropType(type, { x: item.x, y: item.y });
          }}>
          {items.map((w) => <div key={w.id}>{renderItem(w)}</div>)}
        </Responsive>
      )}
    </div>
  );
}
