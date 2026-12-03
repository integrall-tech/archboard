// Comandos do blueprint no editor (spec designer, "Toda alteração é desfazível"): acrescentar, mover,
// ligar, alterar e excluir nós e ligações. Cada comando guarda o blueprint de antes e o devolve ao reverter.
import type { Dashboard, DashboardBlueprint } from '../../modelo';
import type { BlueprintEdge, BlueprintNode } from '../../blueprint/grafo';
import { splitEnd } from '../../blueprint/grafo';
import type { Command } from '../comandos';

type Graph = { nodes: BlueprintNode[]; edges: BlueprintEdge[] };

const graphOf = (doc: Dashboard): Graph => ({ nodes: [...(doc.blueprint?.nodes ?? [])], edges: [...(doc.blueprint?.edges ?? [])] });

/** Comando que troca o grafo inteiro pelo resultado de `change`. */
function changeGraph(label: string, change: (g: Graph) => Graph): Command {
  let before: DashboardBlueprint | undefined;
  return {
    label,
    apply: (doc) => {
      before = doc.blueprint;
      const g = change(graphOf(doc));
      return { ...doc, blueprint: { ...doc.blueprint, nodes: g.nodes, edges: g.edges } };
    },
    revert: (doc) => {
      if (before === undefined) {
        const { blueprint: _b, ...rest } = doc;
        return rest as Dashboard;
      }
      return { ...doc, blueprint: before };
    },
  };
}

export function addNode(node: BlueprintNode): Command {
  return changeGraph('editor.comando.blueprint.adicionar', (g) => ({ ...g, nodes: [...g.nodes, node] }));
}

/** Posições novas de um ou mais nós, ao terminar o arrasto. */
export function moveNodes(positions: ReadonlyMap<string, { x: number; y: number }>): Command {
  return changeGraph('editor.comando.blueprint.mover', (g) => ({
    ...g,
    nodes: g.nodes.map((n) => {
      const p = positions.get(n.id);
      return p ? { ...n, x: Math.round(p.x), y: Math.round(p.y) } : n;
    }),
  }));
}

export function connect(from: string, to: string): Command {
  return changeGraph('editor.comando.blueprint.ligar', (g) =>
    g.edges.some((e) => e.from === from && e.to === to) ? g : { ...g, edges: [...g.edges, { from, to }] });
}

/** Troca campos da configuração de um nó; campo com `undefined` sai. */
export function updateNode(id: string, patch: Partial<BlueprintNode>): Command {
  return changeGraph('editor.comando.blueprint.alterar', (g) => ({
    ...g,
    nodes: g.nodes.map((n) => {
      if (n.id !== id) return n;
      const next: Record<string, unknown> = { ...n, ...patch };
      for (const [k, v] of Object.entries(patch)) if (v === undefined) delete next[k];
      return next as BlueprintNode;
    }),
  }));
}

/** Exclui nós (com as ligações deles) e ligações, pela posição na lista. */
export function removeElements(nodeIds: readonly string[], edgeIndexes: readonly number[]): Command {
  const nodes = new Set(nodeIds);
  const edges = new Set(edgeIndexes);
  return changeGraph('editor.comando.blueprint.excluir', (g) => ({
    nodes: g.nodes.filter((n) => !nodes.has(n.id)),
    edges: g.edges.filter((e, i) => !edges.has(i)
      && !nodes.has(splitEnd(e.from)?.node ?? '') && !nodes.has(splitEnd(e.to)?.node ?? '')),
  }));
}
