// Comandos do editor (RFC-003, seção 7; spec designer, "Toda alteração é desfazível"). Cada comando
// sabe aplicar e reverter a própria alteração sobre o documento, sem mutá-lo: o editor, a IA (patch)
// e os atalhos usam os mesmos comandos.
import type { Dashboard, DashboardTheme, DashboardWidget, GridCell } from '../modelo';

export interface Command {
  /** Chave de mensagem que descreve a alteração (ex.: no menu de desfazer). */
  label: string;
  apply(doc: Dashboard): Dashboard;
  revert(doc: Dashboard): Dashboard;
}

type GridBreakpoint = 'lg' | 'md' | 'sm' | 'xs';

const widgetsOf = (doc: Dashboard) => doc.widgets ?? [];

/** Troca o nome do painel. */
export function renameDashboard(name: string): Command {
  let before = '';
  return {
    label: 'editor.comando.renomear-painel',
    apply: (doc) => { before = doc.name; return { ...doc, name }; },
    revert: (doc) => ({ ...doc, name: before }),
  };
}

/** Altera campos do tema do painel (esquema, paleta, fundo). */
export function setTheme(patch: Partial<DashboardTheme>): Command {
  let before: DashboardTheme | undefined;
  return {
    label: 'editor.comando.tema',
    apply: (doc) => { before = doc.theme; return { ...doc, theme: { ...doc.theme, ...patch } }; },
    revert: (doc) => {
      const { theme: _t, ...rest } = doc;
      return before === undefined ? (rest as Dashboard) : { ...doc, theme: before };
    },
  };
}

/** Acrescenta um widget (no fim, ou na posição dada). */
export function addWidget(widget: DashboardWidget, index?: number): Command {
  return {
    label: 'editor.comando.adicionar',
    apply: (doc) => {
      const list = [...widgetsOf(doc)];
      list.splice(index === undefined ? list.length : Math.max(0, Math.min(index, list.length)), 0, widget);
      return { ...doc, widgets: list };
    },
    revert: (doc) => ({ ...doc, widgets: widgetsOf(doc).filter((w) => w.id !== widget.id) }),
  };
}

/** Ids dos widgets e de todos os descendentes (excluir uma estrutura exclui os filhos, ADR-022). */
export function withDescendants(doc: Dashboard, ids: readonly string[]): Set<string> {
  const out = new Set(ids);
  let grew = true;
  while (grew) {
    grew = false;
    for (const w of widgetsOf(doc)) {
      if (w.parent && out.has(w.parent.id) && !out.has(w.id)) { out.add(w.id); grew = true; }
    }
  }
  return out;
}

/** Exclui widgets (com os filhos das estruturas), guardando a posição de cada um na lista. */
export function removeWidgets(ids: readonly string[]): Command {
  let removed: { index: number; widget: DashboardWidget }[] = [];
  return {
    label: 'editor.comando.excluir',
    apply: (doc) => {
      const gone = withDescendants(doc, ids);
      removed = [];
      widgetsOf(doc).forEach((widget, index) => { if (gone.has(widget.id)) removed.push({ index, widget }); });
      return { ...doc, widgets: widgetsOf(doc).filter((w) => !gone.has(w.id)) };
    },
    revert: (doc) => {
      const list = [...widgetsOf(doc)];
      for (const { index, widget } of removed) list.splice(index, 0, widget);
      return { ...doc, widgets: list };
    },
  };
}

/** Altera campos de primeiro nível de um widget (props, data, style, name, hidden, locked…). */
export function updateWidget(id: string, patch: Partial<DashboardWidget>, label = 'editor.comando.alterar'): Command {
  let before: DashboardWidget | undefined;
  return {
    label,
    apply: (doc) => ({
      ...doc,
      widgets: widgetsOf(doc).map((w) => {
        if (w.id !== id) return w;
        before = w;
        return { ...w, ...patch };
      }),
    }),
    revert: (doc) => ({ ...doc, widgets: widgetsOf(doc).map((w) => (w.id === id && before ? before : w)) }),
  };
}

/** Posição de um widget num breakpoint (edição por breakpoint: os demais não mudam). */
export function setPlacement(id: string, breakpoint: GridBreakpoint, cell: GridCell): Command {
  return updateWidgetWith(id, 'editor.comando.mover', (w) => ({ ...w, placement: { ...w.placement, [breakpoint]: cell } }));
}

function updateWidgetWith(id: string, label: string, change: (w: DashboardWidget) => DashboardWidget): Command {
  let before: DashboardWidget | undefined;
  return {
    label,
    apply: (doc) => ({ ...doc, widgets: widgetsOf(doc).map((w) => { if (w.id !== id) return w; before = w; return change(w); }) }),
    revert: (doc) => ({ ...doc, widgets: widgetsOf(doc).map((w) => (w.id === id && before ? before : w)) }),
  };
}

/** Vários comandos como um passo só de desfazer (ex.: patch da IA, colar vários widgets). */
export function batch(label: string, commands: readonly Command[]): Command {
  return {
    label,
    apply: (doc) => commands.reduce((d, c) => c.apply(d), doc),
    revert: (doc) => [...commands].reverse().reduce((d, c) => c.revert(d), doc),
  };
}
