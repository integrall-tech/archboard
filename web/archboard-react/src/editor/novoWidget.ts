// Widget novo a partir da definição (spec designer, "Novo widget"): id único, tamanho padrão da
// definição e posição no breakpoint em edição; sem esse breakpoint em `lg`, o `lg` vai para o fim.
import type { AnyWidgetDefinition } from '../registro/registro';
import type { Dashboard, DashboardWidget, GridCell } from '../modelo';
import type { EditorBreakpoint } from './store';

/** Primeiro id livre no formato `<tipo>-<n>`. */
export function nextWidgetId(doc: Dashboard, type: string): string {
  const used = new Set((doc.widgets ?? []).map((w) => w.id));
  for (let n = 1; ; n++) {
    const id = `${type}-${n}`;
    if (!used.has(id)) return id;
  }
}

/** Linha logo abaixo do último widget de cima no breakpoint (ou no `lg`, que todo widget de grade tem). */
export function bottomRow(doc: Dashboard, bp: EditorBreakpoint): number {
  let y = 0;
  for (const w of doc.widgets ?? []) {
    if (w.parent) continue;
    const c = w.placement[bp] ?? w.placement.lg;
    if (c) y = Math.max(y, c.y + c.h);
  }
  return y;
}

export interface NewWidgetOptions {
  breakpoint: EditorBreakpoint;
  /** Célula de destino; sem ela, no fim da grade, na primeira coluna. */
  at?: { x: number; y: number };
  columns: number;
}

export function newWidget(doc: Dashboard, def: AnyWidgetDefinition, { breakpoint, at, columns }: NewWidgetOptions): DashboardWidget {
  const { w, h } = def.defaultSize.grid;
  const width = Math.max(1, Math.min(columns, w));
  const cell = (x: number, y: number): GridCell => ({ x: Math.max(0, Math.min(columns - width, x)), y: Math.max(0, y), w: width, h });
  const here = at ? cell(at.x, at.y) : cell(0, bottomRow(doc, breakpoint));
  const placement = breakpoint === 'lg' ? { lg: here } : { lg: cell(0, bottomRow(doc, 'lg')), [breakpoint]: here };
  return { id: nextWidgetId(doc, def.type), type: def.type, typeVersion: def.typeVersion, placement, props: {} };
}

/** Tipos liberados pelo tenant (`widgets.enabled-types`; `*` libera todos). */
export function enabledTypes(setting: unknown): ((type: string) => boolean) {
  if (!Array.isArray(setting) || setting.includes('*')) return () => true;
  const set = new Set(setting.map(String));
  return (type) => set.has(type);
}
