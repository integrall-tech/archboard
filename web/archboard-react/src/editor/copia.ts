// Copiar, colar e duplicar (tarefa 3.3): cópias com ids novos, incluindo os filhos das estruturas
// (ADR-022), com a posição relativa entre elas preservada e no fim da grade de destino.
import type { Dashboard, DashboardWidget, GridCell } from '../modelo';
import { withDescendants } from './comandos';
import { nextWidgetId } from './novoWidget';

/** Formato da área de transferência: um marcador e os widgets copiados. */
export const CLIPBOARD_TYPE = 'application/x-archboard-widgets+json';
export interface ClipboardContent { archboard: 'widgets'; widgets: DashboardWidget[] }

/** Widgets selecionados com os descendentes, na ordem do documento. */
export function collect(doc: Dashboard, ids: readonly string[]): DashboardWidget[] {
  const set = withDescendants(doc, ids);
  return (doc.widgets ?? []).filter((w) => set.has(w.id));
}

export function parseClipboard(text: string | null | undefined): DashboardWidget[] | null {
  if (!text) return null;
  try {
    const c = JSON.parse(text) as Partial<ClipboardContent>;
    return c.archboard === 'widgets' && Array.isArray(c.widgets) ? c.widgets : null;
  } catch {
    return null;
  }
}

const bottomOf = (doc: Dashboard, parentId: string | undefined, slot: string | undefined) => {
  let y = 0;
  for (const w of doc.widgets ?? []) {
    if ((w.parent?.id ?? undefined) !== parentId || (w.parent?.slot ?? undefined) !== slot) continue;
    const c = w.placement.lg;
    if (c) y = Math.max(y, c.y + c.h);
  }
  return y;
};

/**
 * Cópias para inserir no documento: ids novos (`<tipo>-<n>`), pais remapeados dentro do conjunto. As
 * raízes (sem pai no conjunto) ficam no pai original se ele existir no documento, senão na grade do
 * painel; vão para o fim da grade, mantendo a distância entre elas.
 */
export function cloneForInsert(doc: Dashboard, source: readonly DashboardWidget[]): DashboardWidget[] {
  const inSet = new Set(source.map((w) => w.id));
  const exists = new Set((doc.widgets ?? []).map((w) => w.id));
  const ids = new Map<string, string>();
  let working: Dashboard = { ...doc, widgets: [...(doc.widgets ?? [])] };
  for (const w of source) {
    const id = nextWidgetId(working, w.type);
    ids.set(w.id, id);
    working = { ...working, widgets: [...working.widgets, { ...w, id }] };
  }
  const roots = source.filter((w) => !w.parent || !inSet.has(w.parent.id));
  // Deslocamento por grade de destino: a raiz mais alta vai para o fim daquela grade.
  const shift = new Map<string, number>();
  for (const r of roots) {
    const parentId = r.parent && exists.has(r.parent.id) ? r.parent.id : undefined;
    const key = `${parentId ?? ''}|${parentId ? r.parent?.slot ?? '' : ''}`;
    const top = Math.min(...roots.filter((x) => (x.parent && exists.has(x.parent.id) ? x.parent.id : undefined) === parentId).map((x) => x.placement.lg?.y ?? 0));
    if (!shift.has(key)) shift.set(key, bottomOf(doc, parentId, parentId ? r.parent?.slot : undefined) - top);
  }
  return source.map((w) => {
    const copy: DashboardWidget = JSON.parse(JSON.stringify(w));
    copy.id = ids.get(w.id)!;
    if (w.parent && inSet.has(w.parent.id)) {
      copy.parent = { ...w.parent, id: ids.get(w.parent.id)! };
      return copy;
    }
    const keepParent = !!w.parent && exists.has(w.parent.id);
    if (!keepParent) delete copy.parent;
    const key = `${keepParent ? w.parent!.id : ''}|${keepParent ? w.parent!.slot ?? '' : ''}`;
    const dy = shift.get(key) ?? 0;
    const placement: Record<string, GridCell> = {};
    for (const [bp, c] of Object.entries(copy.placement)) {
      if (c && typeof c === 'object' && 'y' in c) placement[bp] = { ...(c as GridCell), y: (c as GridCell).y + dy };
    }
    copy.placement = placement;
    return copy;
  });
}
