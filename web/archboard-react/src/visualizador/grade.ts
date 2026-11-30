// Layout em grade responsivo (tarefa 3.1; ADR-004; spec viewer, "Layout em grade responsivo").
//
// Cada breakpoint usa o `placement` dele; sem ele, o do breakpoint maior mais próximo (e, se não há
// maior, o menor mais próximo). Abaixo do `xs`, um breakpoint próprio de uma coluna empilha os widgets
// na ordem de leitura (linha, depois coluna) do maior layout que o painel define.
import type { DashboardLayout, DashboardWidget, GridCell } from '../modelo';

export const BREAKPOINT_ORDER = ['lg', 'md', 'sm', 'xs'] as const;
export type GridBreakpoint = (typeof BREAKPOINT_ORDER)[number];
/** Breakpoint abaixo do `xs`: uma coluna. Nome interno, não vai para o documento. */
export const STACK = 'stack';
export type ViewerBreakpoint = GridBreakpoint | typeof STACK;

export const DEFAULT_BREAKPOINTS: Readonly<Record<GridBreakpoint, number>> = { lg: 1200, md: 996, sm: 768, xs: 480 };
export const DEFAULT_COLUMNS = 24;
export const DEFAULT_ROW_HEIGHT = 16;
export const DEFAULT_GAP = 8;

export interface GridItem {
  i: string;
  x: number;
  y: number;
  w: number;
  h: number;
  static: true;
}

export interface GridSpec {
  breakpoints: Record<ViewerBreakpoint, number>;
  cols: Record<ViewerBreakpoint, number>;
  layouts: Record<ViewerBreakpoint, GridItem[]>;
  rowHeight: number;
  gap: number;
}

function cellFor(w: DashboardWidget, bp: GridBreakpoint): GridCell | undefined {
  const own = w.placement[bp];
  if (own) return own;
  const at = BREAKPOINT_ORDER.indexOf(bp);
  for (let i = at - 1; i >= 0; i--) {
    const c = w.placement[BREAKPOINT_ORDER[i]!];
    if (c) return c;
  }
  for (let i = at + 1; i < BREAKPOINT_ORDER.length; i++) {
    const c = w.placement[BREAKPOINT_ORDER[i]!];
    if (c) return c;
  }
  return undefined;
}

const clampInt = (n: unknown, min: number, max: number, fallback: number) =>
  typeof n === 'number' && Number.isFinite(n) ? Math.min(max, Math.max(min, Math.round(n))) : fallback;

/** Widgets visíveis em grade: não ocultos e com posição em algum breakpoint. */
export function gridWidgets(widgets: readonly DashboardWidget[]): DashboardWidget[] {
  return widgets.filter((w) => !w.hidden && BREAKPOINT_ORDER.some((bp) => w.placement[bp]));
}

export function buildGrid(layout: DashboardLayout, widgets: readonly DashboardWidget[]): GridSpec {
  const columns = clampInt(layout.columns, 1, 96, DEFAULT_COLUMNS);
  const breakpoints = { ...DEFAULT_BREAKPOINTS };
  for (const bp of BREAKPOINT_ORDER) {
    const v = layout.breakpoints?.[bp];
    if (typeof v === 'number' && v > 0) breakpoints[bp] = v;
  }
  const visible = gridWidgets(widgets);

  const layouts = {} as Record<ViewerBreakpoint, GridItem[]>;
  for (const bp of BREAKPOINT_ORDER) {
    layouts[bp] = visible.map((w) => {
      const c = cellFor(w, bp)!;
      const wCells = clampInt(c.w, 1, columns, columns);
      return { i: w.id, x: clampInt(c.x, 0, columns - wCells, 0), y: clampInt(c.y, 0, 1e6, 0), w: wCells, h: clampInt(c.h, 1, 1e4, 1), static: true };
    });
  }

  // Ordem de leitura do maior layout que o painel define.
  const largest = BREAKPOINT_ORDER.find((bp) => visible.some((w) => w.placement[bp])) ?? 'lg';
  const reading = [...layouts[largest]].sort((a, b) => a.y - b.y || a.x - b.x);
  let y = 0;
  layouts[STACK] = reading.map((it) => {
    const item: GridItem = { i: it.i, x: 0, y, w: 1, h: it.h, static: true };
    y += it.h;
    return item;
  });

  const cols = { lg: columns, md: columns, sm: columns, xs: columns, [STACK]: 1 } as Record<ViewerBreakpoint, number>;
  return {
    breakpoints: { ...breakpoints, [STACK]: 0 },
    cols,
    layouts,
    rowHeight: clampInt(layout.rowHeight, 1, 1000, DEFAULT_ROW_HEIGHT),
    gap: clampInt(layout.gap, 0, 200, DEFAULT_GAP),
  };
}

/** Breakpoint ativo para a largura do contêiner. */
export function breakpointFor(width: number, spec: GridSpec): ViewerBreakpoint {
  for (const bp of BREAKPOINT_ORDER) {
    if (width >= spec.breakpoints[bp]) return bp;
  }
  return STACK;
}
