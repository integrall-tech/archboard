// Grade do editor (tarefas 2.1, 3.1 e 3.2): layout do breakpoint em edição, com arrastar,
// redimensionar e compactação vertical do react-grid-layout; respeita o tamanho mínimo de cada tipo e os
// widgets bloqueados; aceita soltar tipos da biblioteca. Ao fim de cada gesto, as posições que mudaram
// (inclusive as que a compactação empurrou) viram um comando só, só nesse breakpoint.
import type { ReactNode, Ref } from 'react';
import { Responsive, useContainerWidth } from 'react-grid-layout';
import type { DashboardLayout, DashboardWidget, GridCell } from '../modelo';
import type { WidgetRegistry } from '../registro/registro';
import { buildGrid } from '../visualizador/grade';
import { useMeasure } from '../widget/medida';
import type { DragSource } from './Biblioteca';
import { effectiveCell } from './comandos';
import type { EditorBreakpoint } from './store';

interface GradeProps {
  layout: DashboardLayout;
  items: readonly DashboardWidget[];
  breakpoint: EditorBreakpoint;
  renderItem: (w: DashboardWidget) => ReactNode;
  drag: DragSource;
  registry: WidgetRegistry;
  /** Soltou um tipo da biblioteca nesta grade. */
  onDropType: (type: string, at: { x: number; y: number }) => void;
  /** Posições que mudaram no breakpoint em edição. */
  onCells: (cells: ReadonlyMap<string, GridCell>) => void;
  /** Cor do espaço reservado durante o gesto. */
  accent: string;
  testId?: string;
}

interface LayoutItem { i: string; x: number; y: number; w: number; h: number }

/** Elementos que não iniciam arrasto: controles dentro dos widgets e as grades internas das estruturas. */
const CANCEL = 'button, input, textarea, select, a, [role="tab"], [role="slider"], [data-inner-grid] *';

/** Alça de redimensionar (o pacote não traz CSS próprio). */
const handle = (axis: string, ref: Ref<HTMLElement>) => (
  <span ref={ref as Ref<HTMLSpanElement>} className={`react-resizable-handle react-resizable-handle-${axis}`} aria-hidden
    style={{ position: 'absolute', right: 2, bottom: 2, width: 12, height: 12, cursor: 'se-resize', zIndex: 2,
      borderRight: '2px solid currentColor', borderBottom: '2px solid currentColor', opacity: 0.5 }} />
);

function GradeEditavel({ layout, items, breakpoint, renderItem, drag, registry, onDropType, onCells, accent, testId, width, mounted, containerRef }:
  GradeProps & { width: number; mounted: boolean; containerRef: Ref<HTMLDivElement> }) {
  const grid = buildGrid(layout, items);
  const byId = new Map(items.map((w) => [w.id, w]));
  // Só o breakpoint em edição é editável; os outros ficam como estão.
  const editable = grid.layouts[breakpoint].map((it) => {
    const w = byId.get(it.i);
    const min = w ? registry.get(w.type)?.minSize.grid : undefined;
    return { ...it, static: false, minW: min?.w, minH: min?.h, isDraggable: !w?.locked, isResizable: !w?.locked };
  });
  const layouts = { ...grid.layouts, [breakpoint]: editable };
  const sizeOf = (type: string | null) => {
    const def = type ? registry.get(type) : undefined;
    return def ? { w: def.defaultSize.grid.w, h: def.defaultSize.grid.h } : undefined;
  };
  const commit = (result: readonly LayoutItem[]) => {
    const changed = new Map<string, GridCell>();
    for (const it of result) {
      const w = byId.get(it.i);
      if (!w) continue;
      // Igual à posição efetiva (própria ou herdada do maior): não grava nada.
      const c = effectiveCell(w, breakpoint);
      const same = !!c && c.x === it.x && c.y === it.y && c.w === it.w && c.h === it.h;
      if (!same) changed.set(it.i, { x: it.x, y: it.y, w: it.w, h: it.h });
    }
    if (changed.size > 0) onCells(changed);
  };
  return (
    <div ref={containerRef} data-testid={testId} data-breakpoint={mounted ? breakpoint : ''} style={{ minHeight: 120, position: 'relative' }}>
      <style>{`[data-editor-grid] .react-grid-placeholder{background:${accent};opacity:.2;border-radius:6px}`}</style>
      {mounted && width > 0 && (
        <div data-editor-grid>
          {/* Remonta ao trocar o breakpoint em edição: o react-grid-layout guarda os layouts da montagem. */}
          <Responsive key={breakpoint} width={width} breakpoint={breakpoint} breakpoints={grid.breakpoints} cols={grid.cols} layouts={layouts}
            rowHeight={grid.rowHeight} margin={[grid.gap, grid.gap]}
            dragConfig={{ enabled: true, threshold: 4, cancel: CANCEL }}
            resizeConfig={{ enabled: true, handles: ['se'], handleComponent: handle }}
            onDragStop={(l) => commit(l as readonly LayoutItem[])}
            onResizeStop={(l) => commit(l as readonly LayoutItem[])}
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
        </div>
      )}
    </div>
  );
}

/** Grade do painel no editor: largura da prancha. */
export function GradeDoEditor(props: GradeProps) {
  // Mede antes de montar, como a grade do visualizador.
  const { width, containerRef, mounted } = useContainerWidth({ measureBeforeMount: true });
  return <GradeEditavel {...props} testId={props.testId ?? 'editor-grid'} width={width} mounted={mounted} containerRef={containerRef} />;
}

/** Grade interna de uma estrutura no editor: largura do pai, medida pelo ResizeObserver. */
export function GradeInternaDoEditor(props: GradeProps) {
  const { ref, width } = useMeasure<HTMLDivElement>();
  return <div data-inner-grid><GradeEditavel {...props} width={width} mounted={width > 0} containerRef={ref} /></div>;
}
