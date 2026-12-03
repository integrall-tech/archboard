// Grafo do blueprint no cliente (RFC-004, seção 1.3): portas de cada tipo de nó, ligações "nó:porta",
// ciclo só através de timer, nós órfãos e a configuração inicial de um nó novo. As mesmas regras do
// BlueprintValidator do núcleo; o editor as usa para recusar antes de salvar.
import type { WidgetDefinition } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import type { BlueprintEdge, BlueprintNode } from '../modelo/gerado/dashboard.v1';

export type { BlueprintEdge, BlueprintNode };
export type NodeKind = BlueprintNode['kind'];

/** Tipos de nó na ordem da paleta; `widget` entra pela lista de widgets do painel. */
export const NODE_KINDS: readonly NodeKind[] = ['condition', 'transform', 'variable', 'timer', 'visibility', 'popup', 'navigate', 'stream'];

export interface Ports { inputs: readonly string[]; outputs: readonly string[] }

const FIXED: Record<Exclude<NodeKind, 'widget'>, Ports> = {
  condition: { inputs: ['in'], outputs: ['true', 'false'] },
  transform: { inputs: ['in'], outputs: ['out'] },
  variable: { inputs: ['set'], outputs: ['changed'] },
  timer: { inputs: ['start', 'stop'], outputs: ['tick'] },
  visibility: { inputs: ['show', 'hide', 'toggle'], outputs: [] },
  popup: { inputs: ['open', 'close'], outputs: ['closed'] },
  navigate: { inputs: ['go'], outputs: [] },
  stream: { inputs: [], outputs: ['message'] },
};

/** Ação que todo widget com dataset recebe do invólucro, sem declarar (RFC-004, seção 1.3). */
export const RELOAD_ACTION = 'recarregar';

interface Registry { get(type: string): WidgetDefinition | undefined }

/**
 * Portas de um nó. No nó `widget`, as saídas são os `events` da definição e as entradas, as `actions` mais
 * `recarregar` quando o widget tem dataset. Widget removido ou de tipo desconhecido não tem portas.
 */
export function portsOf(node: BlueprintNode, doc: Dashboard, registry: Registry): Ports {
  if (node.kind !== 'widget') return FIXED[node.kind];
  const widget = (doc.widgets ?? []).find((w) => w.id === node.ref);
  const def = widget && registry.get(widget.type);
  if (!widget || !def) return { inputs: [], outputs: [] };
  const inputs = def.actions.map((a) => a.name);
  if (widget.data?.dataset && !inputs.includes(RELOAD_ACTION)) inputs.push(RELOAD_ACTION);
  return { inputs, outputs: def.events.map((e) => e.name) };
}

/** "nó:porta" em partes; `undefined` quando o formato não serve. */
export function splitEnd(end: string): { node: string; port: string } | undefined {
  const i = end.indexOf(':');
  if (i <= 0 || i === end.length - 1 || end.indexOf(':', i + 1) >= 0) return undefined;
  return { node: end.slice(0, i), port: end.slice(i + 1) };
}

/**
 * A ligação de `from` para `to` fecha um ciclo que não passa por `timer`? Sem os timers, o grafo tem de
 * continuar acíclico: há ciclo quando `to` já alcança `from` por nós que não são timer.
 */
export function closesCycle(nodes: readonly BlueprintNode[], edges: readonly BlueprintEdge[], from: string, to: string): boolean {
  const kind = new Map(nodes.map((n) => [n.id, n.kind]));
  if (kind.get(from) === 'timer' || kind.get(to) === 'timer') return false;
  const next = new Map<string, string[]>();
  for (const e of edges) {
    const a = splitEnd(e.from)?.node;
    const b = splitEnd(e.to)?.node;
    if (a && b) next.set(a, [...(next.get(a) ?? []), b]);
  }
  const seen = new Set<string>();
  const stack = [to];
  while (stack.length > 0) {
    const v = stack.pop()!;
    if (v === from) return true;
    if (seen.has(v) || kind.get(v) === 'timer') continue;
    seen.add(v);
    stack.push(...(next.get(v) ?? []));
  }
  return false;
}

/** Ids de widget que um nó usa: `ref` de widget e stream, `targets` de visibility, grupo de popup. */
export function widgetRefs(node: BlueprintNode): string[] {
  const out: string[] = [];
  if ((node.kind === 'widget' || node.kind === 'stream') && typeof node.ref === 'string') out.push(node.ref);
  if (node.kind === 'visibility') out.push(...(node.targets ?? []));
  if (node.kind === 'popup' && node.target?.type === 'group' && typeof node.target.ref === 'string') out.push(node.target.ref);
  return out;
}

/** Nós que apontam para widget que não existe mais: bloqueiam a publicação (spec blueprint, "Widget removido"). */
export function orphanNodes(doc: Dashboard): string[] {
  const ids = new Set((doc.widgets ?? []).map((w) => w.id));
  return (doc.blueprint?.nodes ?? []).filter((n) => widgetRefs(n).some((r) => !ids.has(r))).map((n) => n.id);
}

/** Próximo id livre, `n1`, `n2`... */
export function nextNodeId(doc: Dashboard): string {
  const used = new Set((doc.blueprint?.nodes ?? []).map((n) => n.id));
  let i = used.size + 1;
  while (used.has(`n${i}`)) i++;
  return `n${i}`;
}

/** O que o editor sabe do tenant para criar um nó já válido. */
export interface NodeContext {
  /** `data.min-refresh`, em segundos. */
  minRefreshSeconds: number;
  /** `blueprint.navigate-routes`. */
  routes: readonly string[];
  /** `publish.slots`. */
  slots: readonly string[];
}

/** Intervalo inicial do temporizador, quando o piso do tenant é menor. */
const DEFAULT_TIMER_SECONDS = 60;

const isPopupGroup = (w: DashboardWidget) => w.type === 'group' && w.popupOnly === true;

/**
 * Configuração inicial de um nó novo. O núcleo recusa salvar nó incompleto, e o salvamento automático para
 * no erro: por isso o nó já nasce válido, ou não nasce. Sem como nascer válido, devolve a chave da mensagem
 * que explica o que falta.
 */
export function newNodeConfig(kind: Exclude<NodeKind, 'widget'>, doc: Dashboard, ctx: NodeContext):
  { config: Partial<BlueprintNode> } | { missing: string } {
  const widgets = doc.widgets ?? [];
  switch (kind) {
    case 'condition':
    case 'transform':
      return { config: { expr: 'valor' } };
    case 'variable': {
      const key = doc.variables?.[0]?.key;
      return key ? { config: { key } } : { missing: 'blueprint.falta.variavel' };
    }
    case 'timer':
      return { config: { intervalSeconds: Math.max(DEFAULT_TIMER_SECONDS, Math.ceil(ctx.minRefreshSeconds)) } };
    case 'visibility': {
      const first = widgets.find((w) => !w.parent);
      return first ? { config: { targets: [first.id] } } : { missing: 'blueprint.falta.widget' };
    }
    case 'popup': {
      const group = widgets.find(isPopupGroup);
      if (group) return { config: { target: { type: 'group', ref: group.id } } };
      const slot = ctx.slots[0];
      return slot ? { config: { target: { type: 'dashboard', slot } } } : { missing: 'blueprint.falta.popup' };
    }
    case 'navigate': {
      const route = ctx.routes[0];
      return route ? { config: { target: { type: 'route', route } } } : { missing: 'blueprint.falta.rota' };
    }
    case 'stream': {
      const first = widgets.find((w) => w.data?.dataset);
      return first ? { config: { ref: first.id } } : { missing: 'blueprint.falta.widget-com-dados' };
    }
  }
}
