// Patch do assistente no designer (add-design-assistant, 4.2 e 4.3; RFC-004, seção 2.2). O núcleo já validou o
// patch; aqui ele vira a camada de rascunho (o painel com o patch e as marcas do que muda) e, ao aceitar, um comando
// só do editor, com os ids provisórios trocados pelos definitivos.
import type { AssistantPatch, AssistantPatchOp, AssistantWidgetType } from '../api/tipos';
import type { Command } from '../editor/comandos';
import { nextWidgetId } from '../editor/novoWidget';
import { setPath } from '../editor/formulario/caminho';
import type { AnyWidgetDefinition } from '../registro/registro';
import type { Translator } from '../i18n/i18n';
import { resolveText } from '../contrato/texto';
import type { Dashboard, DashboardWidget } from '../modelo';

/** Id provisório de widget novo (ADR-009, adendo de 03/12/2026, item 1). */
export const PROVISIONAL_ID = /^novo-[1-9][0-9]*$/;

export interface PatchResult {
  doc: Dashboard;
  /** Widgets criados, alterados (inclusive movidos) e removidos (com os filhos). */
  added: ReadonlySet<string>;
  changed: ReadonlySet<string>;
  removed: ReadonlySet<string>;
}

type Obj = Record<string, unknown>;
const isObj = (v: unknown): v is Obj => v !== null && typeof v === 'object' && !Array.isArray(v);

/** Aplica o patch sem mutar o painel. Operação fora do formato é ignorada: quem valida é o núcleo. */
export function applyPatch(doc: Dashboard, patch: AssistantPatch): PatchResult {
  let widgets: DashboardWidget[] = [...(doc.widgets ?? [])];
  let next: Dashboard = { ...doc };
  const added = new Set<string>();
  const changed = new Set<string>();
  const removed = new Set<string>();
  const replace = (id: string, f: (w: DashboardWidget) => DashboardWidget) => {
    widgets = widgets.map((w) => (w.id === id ? f(w) : w));
    if (!added.has(id)) changed.add(id);
  };
  for (const op of patch.ops ?? []) {
    switch (op.op) {
      case 'addWidget':
        if (isObj(op.widget) && typeof op.widget.id === 'string') {
          widgets.push(op.widget as unknown as DashboardWidget);
          added.add(op.widget.id);
        }
        break;
      case 'updateWidget':
        if (isObj(op.set) && widgets.some((w) => w.id === op.id)) {
          replace(op.id, (w) => {
            let r = w as unknown as Obj;
            for (const [path, value] of Object.entries(op.set)) r = setPath(r, path, value === null ? undefined : value);
            return r as unknown as DashboardWidget;
          });
        }
        break;
      case 'moveWidget':
        if (isObj(op.placement) && widgets.some((w) => w.id === op.id)) {
          replace(op.id, (w) => ({ ...w, placement: op.placement as DashboardWidget['placement'] }));
        }
        break;
      case 'removeWidget': {
        const gone = new Set([op.id]);
        for (let grew = true; grew;) {
          grew = false;
          for (const w of widgets) if (w.parent && gone.has(w.parent.id) && !gone.has(w.id)) { gone.add(w.id); grew = true; }
        }
        widgets = widgets.filter((w) => !gone.has(w.id));
        for (const id of gone) {
          if (added.has(id)) added.delete(id); else removed.add(id);
          changed.delete(id);
        }
        next = { ...next, filters: next.filters?.map((f) => ({ ...f, targets: (f.targets ?? []).filter((t) => !gone.has(t)) })) };
        break;
      }
      case 'addVariable':
        if (isObj(op.variable)) next = { ...next, variables: [...(next.variables ?? []), op.variable as never] };
        break;
      case 'addFilter':
        if (isObj(op.filter)) next = { ...next, filters: [...(next.filters ?? []), op.filter as never] };
        break;
      case 'setTheme':
        if (isObj(op.theme)) next = { ...next, theme: { ...(next.theme ?? {}), ...op.theme } };
        break;
      case 'setLayout':
        if (isObj(op.layout)) next = { ...next, layout: { ...next.layout, ...op.layout } };
        break;
    }
  }
  return { doc: { ...next, widgets }, added, changed, removed };
}

/** Troca os ids provisórios pelos definitivos do painel, com as referências dentro do patch. */
export function finalizePatch(doc: Dashboard, patch: AssistantPatch): { patch: AssistantPatch; ids: ReadonlyMap<string, string> } {
  const ids = new Map<string, string>();
  let used: Dashboard = doc;
  for (const op of patch.ops ?? []) {
    if (op.op !== 'addWidget' || !isObj(op.widget)) continue;
    const id = op.widget.id;
    const type = typeof op.widget.type === 'string' ? op.widget.type : 'widget';
    if (typeof id === 'string' && PROVISIONAL_ID.test(id)) {
      const final = nextWidgetId(used, type);
      ids.set(id, final);
      used = { ...used, widgets: [...(used.widgets ?? []), { id: final } as DashboardWidget] };
    }
  }
  const map = (id: unknown) => (typeof id === 'string' ? ids.get(id) ?? id : id);
  const ops = (patch.ops ?? []).map((op): AssistantPatchOp => {
    switch (op.op) {
      case 'addWidget': {
        const w = { ...op.widget, id: map(op.widget.id) } as Obj;
        if (isObj(w.parent)) w.parent = { ...w.parent, id: map(w.parent.id) };
        return { ...op, widget: w };
      }
      case 'updateWidget':
        return { ...op, id: map(op.id) as string };
      case 'moveWidget':
        return { ...op, id: map(op.id) as string };
      case 'removeWidget':
        return { ...op, id: map(op.id) as string };
      case 'addFilter':
        return { ...op, filter: { ...op.filter, targets: Array.isArray(op.filter.targets) ? op.filter.targets.map(map) : op.filter.targets } };
      default:
        return op;
    }
  });
  return { patch: { ...patch, ops }, ids };
}

/** O patch aceito como um comando só: um desfazer volta o painel a como estava antes de aceitar. */
export function patchCommand(patch: AssistantPatch): Command {
  let before: Dashboard | undefined;
  return {
    label: 'editor.comando.assistente',
    apply(doc) {
      before = doc;
      return applyPatch(doc, patch).doc;
    },
    revert(doc) {
      return before ?? doc;
    },
  };
}

export type DraftMark = 'added' | 'changed' | 'removed';

/**
 * A camada de rascunho: o painel com o patch, mais os widgets removidos (para aparecerem riscados), todos
 * travados, e a marca de cada widget que muda.
 */
export function draftLayer(doc: Dashboard, patch: AssistantPatch): { doc: Dashboard; marks: ReadonlyMap<string, DraftMark> } {
  const r = applyPatch(doc, patch);
  const marks = new Map<string, DraftMark>();
  r.added.forEach((id) => marks.set(id, 'added'));
  r.changed.forEach((id) => marks.set(id, 'changed'));
  r.removed.forEach((id) => marks.set(id, 'removed'));
  const removed = (doc.widgets ?? []).filter((w) => r.removed.has(w.id));
  const widgets = [...(r.doc.widgets ?? []), ...removed].map((w) => ({ ...w, locked: true }));
  return { doc: { ...r.doc, widgets }, marks };
}

/** Catálogo de tipos para a sessão: os tipos do registro liberados pelo tenant, com a descrição no idioma do autor. */
export function widgetCatalog(definitions: readonly AnyWidgetDefinition[], allowed: (type: string) => boolean,
                              i18n: Translator): AssistantWidgetType[] {
  return definitions.filter((d) => allowed(d.type)).map((d) => {
    const entry: AssistantWidgetType = {
      type: d.type, typeVersion: d.typeVersion, category: d.category,
      aiDescription: resolveText(d.aiDescription, i18n),
      defaultSize: { grid: d.defaultSize.grid, canvas: d.defaultSize.canvas },
      // Só os caminhos e tipos dos campos: o suficiente para o agente preencher props.
      configSchema: { fields: d.configSchema.tabs.flatMap((t) => t.fields.map((f) => ({ path: f.path, kind: f.kind }))) },
    };
    if (d.dataContract) {
      entry.dataContract = { roles: d.dataContract.roles.map((r) => ({ key: r.key, type: r.type, required: r.required, multiple: r.multiple ?? false })) };
    }
    return entry;
  });
}
