// Comandos do editor (RFC-003, seção 7; spec designer, "Toda alteração é desfazível"). Cada comando
// sabe aplicar e reverter a própria alteração sobre o documento, sem mutá-lo: o editor, a IA (patch)
// e os atalhos usam os mesmos comandos.
import type { Dashboard, DashboardTheme, DashboardWidget, GridCell } from '../modelo';
import { setPath as setPathImmutable } from './formulario/caminho';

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

/** Move o widget na lista (ordem das camadas e de leitura entre widgets do mesmo pai). */
export function reorderWidget(id: string, toIndex: number): Command {
  let from = -1;
  return {
    label: 'editor.comando.reordenar',
    apply: (doc) => {
      const list = [...widgetsOf(doc)];
      from = list.findIndex((w) => w.id === id);
      if (from < 0) return doc;
      const [w] = list.splice(from, 1);
      list.splice(Math.max(0, Math.min(toIndex, list.length)), 0, w!);
      return { ...doc, widgets: list };
    },
    revert: (doc) => {
      const list = [...widgetsOf(doc)];
      const at = list.findIndex((w) => w.id === id);
      if (at < 0 || from < 0) return doc;
      const [w] = list.splice(at, 1);
      list.splice(from, 0, w!);
      return { ...doc, widgets: list };
    },
  };
}

type Variable = NonNullable<Dashboard['variables']>[number];

/** Acrescenta uma variável global (RFC-004, seção 1.1). */
export function addVariable(variable: Variable): Command {
  return {
    label: 'editor.comando.variavel',
    apply: (doc) => ({ ...doc, variables: [...(doc.variables ?? []), variable] }),
    revert: (doc) => ({ ...doc, variables: (doc.variables ?? []).filter((v) => v.key !== variable.key) }),
  };
}

/** Troca a definição de uma variável (a chave pode mudar). */
export function updateVariable(key: string, next: Variable): Command {
  let before: Variable | undefined;
  return {
    label: 'editor.comando.variavel',
    apply: (doc) => ({ ...doc, variables: (doc.variables ?? []).map((v) => { if (v.key !== key) return v; before = v; return next; }) }),
    revert: (doc) => ({ ...doc, variables: (doc.variables ?? []).map((v) => (v.key === next.key && before ? before : v)) }),
  };
}

/** Exclui uma variável, guardando a posição. Os filtros dela também saem. */
export function removeVariable(key: string): Command {
  let removed: { index: number; variable: Variable } | undefined;
  let filters: Dashboard['filters'];
  return {
    label: 'editor.comando.variavel',
    apply: (doc) => {
      const list = doc.variables ?? [];
      const index = list.findIndex((v) => v.key === key);
      if (index < 0) return doc;
      removed = { index, variable: list[index]! };
      filters = doc.filters;
      const next: Dashboard = { ...doc, variables: list.filter((v) => v.key !== key) };
      if (doc.filters) next.filters = doc.filters.filter((f) => f.variable !== key);
      return next;
    },
    revert: (doc) => {
      if (!removed) return doc;
      const list = [...(doc.variables ?? [])];
      list.splice(removed.index, 0, removed.variable);
      const next: Dashboard = { ...doc, variables: list };
      if (filters !== undefined) next.filters = filters;
      return next;
    },
  };
}

/** Várias posições num breakpoint como um passo só (arrasto ou redimensionamento com compactação). */
export function setPlacements(breakpoint: GridBreakpoint, cells: ReadonlyMap<string, GridCell>): Command {
  return batch('editor.comando.mover', [...cells].map(([id, cell]) => setPlacement(id, breakpoint, cell)));
}

const BP_ORDER: readonly GridBreakpoint[] = ['lg', 'md', 'sm', 'xs'];

/** Posição efetiva num breakpoint: a própria, ou a do maior mais próximo (ou do menor), como no visualizador. */
export function effectiveCell(w: DashboardWidget, bp: GridBreakpoint): GridCell | undefined {
  const own = w.placement[bp];
  if (own) return own;
  const at = BP_ORDER.indexOf(bp);
  for (let i = at - 1; i >= 0; i--) { const c = w.placement[BP_ORDER[i]!]; if (c) return c; }
  for (let i = at + 1; i < BP_ORDER.length; i++) { const c = w.placement[BP_ORDER[i]!]; if (c) return c; }
  return undefined;
}

/** Redefine um breakpoint a partir de outro (spec designer, "Edição por breakpoint"): copia as posições. */
export function resetBreakpoint(target: GridBreakpoint, source: GridBreakpoint): Command {
  let before = new Map<string, GridCell | undefined>();
  return {
    label: 'editor.comando.redefinir',
    apply: (doc) => {
      before = new Map();
      return {
        ...doc,
        widgets: widgetsOf(doc).map((w) => {
          const from = effectiveCell(w, source);
          if (!from) return w;
          before.set(w.id, w.placement[target]);
          return { ...w, placement: { ...w.placement, [target]: { ...from } } };
        }),
      };
    },
    revert: (doc) => ({
      ...doc,
      widgets: widgetsOf(doc).map((w) => {
        if (!before.has(w.id)) return w;
        const prev = before.get(w.id);
        const placement = { ...w.placement };
        if (prev) placement[target] = prev; else delete placement[target];
        return { ...w, placement };
      }),
    }),
  };
}

/** Insere vários widgets prontos (colar, duplicar) como um passo só. */
export function insertWidgets(widgets: readonly DashboardWidget[], label = 'editor.comando.colar'): Command {
  return batch(label, widgets.map((w) => addWidget(w)));
}

/**
 * Leva o widget para outra grade (ADR-022): para dentro de uma estrutura (pai e slot) ou para a grade do
 * painel (sem pai). Fica no fim da grade de destino, com a mesma largura e altura; as posições dos outros
 * breakpoints, que eram da grade antiga, saem.
 */
export function moveToParent(id: string, parent: { id: string; slot?: string } | undefined): Command {
  return {
    label: 'editor.comando.mover-para',
    ...(() => {
      let before: DashboardWidget | undefined;
      return {
        apply: (doc: Dashboard) => {
          const w = widgetsOf(doc).find((x) => x.id === id);
          if (!w) return doc;
          before = w;
          let bottom = 0;
          for (const x of widgetsOf(doc)) {
            if (x.id === id || (x.parent?.id ?? undefined) !== parent?.id || (x.parent?.slot ?? undefined) !== parent?.slot) continue;
            const c = x.placement.lg;
            if (c) bottom = Math.max(bottom, c.y + c.h);
          }
          const cell = effectiveCell(w, 'lg') ?? { x: 0, y: 0, w: 6, h: 6 };
          const moved: DashboardWidget = { ...w, placement: { lg: { x: 0, y: bottom, w: cell.w, h: cell.h } } };
          if (parent) moved.parent = parent.slot ? { id: parent.id, slot: parent.slot } : { id: parent.id };
          else delete moved.parent;
          return { ...doc, widgets: widgetsOf(doc).map((x) => (x.id === id ? moved : x)) };
        },
        revert: (doc: Dashboard) => ({ ...doc, widgets: widgetsOf(doc).map((x) => (x.id === id && before ? before : x)) }),
      };
    })(),
  };
}

/** Uma prop do widget por caminho (formulário do painel direito); `undefined` volta ao padrão. */
export function setWidgetProp(id: string, path: string, value: unknown): Command {
  return updateWidgetWith(id, 'editor.comando.propriedade', (w) => ({ ...w, props: setPathImmutable(w.props, path, value) }));
}

/** Uma chave do estilo do widget (RFC-003, seção 4.1); `undefined` volta ao tema. */
export function setWidgetStyle(id: string, key: string, value: unknown): Command {
  return updateWidgetWith(id, 'editor.comando.estilo', (w) => {
    const style: Record<string, unknown> = { ...(w.style ?? {}) };
    if (value === undefined || value === '') delete style[key]; else style[key] = value;
    const next = { ...w, style };
    if (Object.keys(style).length === 0) delete (next as { style?: unknown }).style;
    return next;
  });
}

/** Filtro cruzado sem blueprint: liga o evento a uma variável, ou desliga (RFC-004, seção 1.2). */
export function setInteraction(id: string, event: string, variable: string | undefined): Command {
  return updateWidgetWith(id, 'editor.comando.interacao', (w) => {
    const others = (w.interactions ?? []).filter((i) => i.event !== event);
    const interactions = variable ? [...others, { event, variable }] : others;
    const next = { ...w, interactions };
    if (interactions.length === 0) delete (next as { interactions?: unknown }).interactions;
    return next;
  });
}

/** Campos do layout do painel (espaçamento, colunas, altura da linha). */
export function setLayout(patch: Partial<Dashboard['layout']>): Command {
  let before: Dashboard['layout'] | undefined;
  return {
    label: 'editor.comando.layout',
    apply: (doc) => {
      before = doc.layout;
      const layout = { ...doc.layout, ...patch };
      for (const [k, v] of Object.entries(patch)) if (v === undefined) delete (layout as Record<string, unknown>)[k];
      return { ...doc, layout };
    },
    revert: (doc) => ({ ...doc, layout: before ?? doc.layout }),
  };
}

/** Intervalo de atualização automática em segundos; `undefined` desliga (RFC-003, seção 2). */
export function setRefresh(intervalSeconds: number | undefined): Command {
  let before: Dashboard['refresh'];
  return {
    label: 'editor.comando.atualizacao',
    apply: (doc) => {
      before = doc.refresh;
      const next = { ...doc };
      if (intervalSeconds === undefined) delete next.refresh; else next.refresh = { ...doc.refresh, intervalSeconds };
      return next;
    },
    revert: (doc) => {
      const next = { ...doc };
      if (before === undefined) delete next.refresh; else next.refresh = before;
      return next;
    },
  };
}

type Filter = NonNullable<Dashboard['filters']>[number];

/** Acrescenta um filtro global (RFC-004, seção 1.2). */
export function addFilter(filter: Filter): Command {
  return {
    label: 'editor.comando.filtro',
    apply: (doc) => ({ ...doc, filters: [...(doc.filters ?? []), filter] }),
    revert: (doc) => ({ ...doc, filters: (doc.filters ?? []).filter((f) => f.id !== filter.id) }),
  };
}

/** Exclui um filtro global; as variáveis e os parâmetros dos widgets ficam como estão. */
export function removeFilter(id: string): Command {
  let removed: { index: number; filter: Filter } | undefined;
  return {
    label: 'editor.comando.filtro',
    apply: (doc) => {
      const list = doc.filters ?? [];
      const index = list.findIndex((f) => f.id === id);
      if (index < 0) return doc;
      removed = { index, filter: list[index]! };
      return { ...doc, filters: list.filter((f) => f.id !== id) };
    },
    revert: (doc) => {
      if (!removed) return doc;
      const list = [...(doc.filters ?? [])];
      list.splice(removed.index, 0, removed.filter);
      return { ...doc, filters: list };
    },
  };
}

/**
 * Marca ou desmarca um widget como afetado pelo filtro (spec designer, "Filtros globais sem blueprint").
 * Marcar liga o parâmetro do dataset a `{{variável}}`, porque é pelo parâmetro que o visualizador
 * recarrega; desmarcar tira a ligação, se o parâmetro ainda apontar para a variável.
 */
export function setFilterTarget(filterId: string, widgetId: string, on: boolean, param?: string): Command {
  let before: { filters: Dashboard['filters']; widget?: DashboardWidget } | undefined;
  return {
    label: 'editor.comando.filtro',
    apply: (doc) => {
      const filter = (doc.filters ?? []).find((f) => f.id === filterId);
      if (!filter) return doc;
      const w = widgetsOf(doc).find((x) => x.id === widgetId);
      before = { filters: doc.filters, widget: w };
      const targets = on ? [...new Set([...filter.targets, widgetId])] : filter.targets.filter((x) => x !== widgetId);
      const filters = (doc.filters ?? []).map((f) => (f.id === filterId ? { ...f, targets } : f));
      const ref = `{{${filter.variable}}}`;
      const widgets = widgetsOf(doc).map((x) => {
        if (x.id !== widgetId || !x.data) return x;
        const params: Record<string, unknown> = { ...(x.data.params ?? {}) };
        if (on && param) params[param] = ref;
        if (!on) for (const [k, v] of Object.entries(params)) if (v === ref) delete params[k];
        return { ...x, data: { ...x.data, params } };
      });
      return { ...doc, filters, widgets };
    },
    revert: (doc) => {
      if (!before) return doc;
      const next: Dashboard = { ...doc, widgets: widgetsOf(doc).map((x) => (x.id === widgetId && before!.widget ? before!.widget : x)) };
      if (before.filters === undefined) delete next.filters; else next.filters = before.filters;
      return next;
    },
  };
}
