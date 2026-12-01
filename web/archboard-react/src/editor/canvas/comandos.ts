// Comandos do canvas livre (add-free-canvas, grupo 2): cada ação do motor é um único passo de desfazer.
// Guardam a lista de widgets de antes e a devolvem ao reverter, o que serve a mover, agrupar e reordenar.
import type { Dashboard, DashboardWidget } from '../../modelo';
import type { Command } from '../comandos';
import type { AnyWidgetDefinition } from '../../registro/registro';
import { agrupar, desagrupar, reordenar, type Caixa, type Ordem } from './geometria';

const widgetsOf = (doc: Dashboard) => doc.widgets ?? [];

/** Posição de canvas de um widget. */
export function caixaDe(w: DashboardWidget): Caixa {
  const p = (w.placement ?? {}) as Partial<Caixa>;
  return { x: p.x ?? 0, y: p.y ?? 0, w: p.w ?? 100, h: p.h ?? 100, rotation: p.rotation ?? 0, z: p.z ?? 0 };
}

const comoPlacement = (c: Caixa) => ({ x: c.x, y: c.y, w: c.w, h: c.h, rotation: c.rotation ?? 0, z: c.z ?? 0 }) as unknown as DashboardWidget['placement'];

/** Troca a lista de widgets por uma função dela, com a de antes guardada para reverter. */
function trocarWidgets(label: string, f: (ws: readonly DashboardWidget[]) => DashboardWidget[]): Command {
  let antes: DashboardWidget[] | undefined;
  return {
    label,
    apply: (doc) => {
      antes = [...widgetsOf(doc)];
      return { ...doc, widgets: f(antes) };
    },
    revert: (doc) => (antes ? { ...doc, widgets: antes } : doc),
  };
}

/** Novas posições de canvas, de um ou vários widgets: mover, redimensionar, girar, alinhar, distribuir. */
export function setCanvasPlacements(caixas: ReadonlyMap<string, Caixa>, label = 'editor.comando.mover'): Command {
  return trocarWidgets(label, (ws) => ws.map((w) => {
    const c = caixas.get(w.id);
    return c ? { ...w, placement: comoPlacement({ ...caixaDe(w), ...c }) } : w;
  }));
}

/** Agrupa os widgets (mesmo pai) num `group` novo, com posições relativas a ele (ADR-022, item 7). */
export function agruparWidgets(ids: readonly string[], grupoId: string, typeVersion = 1): Command {
  return trocarWidgets('editor.comando.agrupar', (ws) => {
    const sel = ws.filter((w) => ids.includes(w.id));
    if (sel.length < 2) return [...ws];
    const pai = sel[0]!.parent;
    const { grupo, filhos } = agrupar(new Map(sel.map((w) => [w.id, caixaDe(w)])));
    const z = Math.max(...sel.map((w) => caixaDe(w).z ?? 0));
    const novo: DashboardWidget = {
      id: grupoId, type: 'group', typeVersion, placement: comoPlacement({ ...grupo, z }), props: {}, ...(pai ? { parent: pai } : {}),
    };
    // O grupo entra onde estava o primeiro selecionado; os filhos ficam logo depois, na ordem da lista.
    const primeiro = ws.findIndex((w) => ids.includes(w.id));
    const resto = ws.filter((w) => !ids.includes(w.id));
    const filhosW = sel.map((w) => ({ ...w, parent: { id: grupoId }, placement: comoPlacement(filhos.get(w.id)!) }));
    const pos = resto.findIndex((_, i) => i >= primeiro) === -1 ? resto.length : primeiro;
    return [...resto.slice(0, pos), novo, ...filhosW, ...resto.slice(pos)];
  });
}

/** Desfaz o grupo: os filhos voltam a posições absolutas (com a rotação do grupo incorporada) e o grupo sai. */
export function desagruparWidget(grupoId: string): Command {
  return trocarWidgets('editor.comando.desagrupar', (ws) => {
    const grupo = ws.find((w) => w.id === grupoId);
    if (!grupo || grupo.type !== 'group') return [...ws];
    const filhos = ws.filter((w) => w.parent?.id === grupoId);
    const abs = desagrupar(caixaDe(grupo), new Map(filhos.map((w) => [w.id, caixaDe(w)])));
    const zGrupo = caixaDe(grupo).z ?? 0;
    return ws.filter((w) => w.id !== grupoId).map((w) => {
      if (w.parent?.id !== grupoId) return w;
      const { parent: _p, ...semPai } = w;
      const c = abs.get(w.id)!;
      return { ...semPai, ...(grupo.parent ? { parent: grupo.parent } : {}), placement: comoPlacement({ ...c, z: zGrupo }) };
    });
  });
}

/** Ordem de empilhamento entre irmãos (mesmo pai): para frente, para trás, topo ou fundo. */
export function reordenarCamadas(ids: readonly string[], ordem: Ordem): Command {
  return trocarWidgets('editor.comando.ordem', (ws) => {
    const sel = new Set(ids);
    const pai = ws.find((w) => sel.has(w.id))?.parent?.id;
    const irmaos = ws.filter((w) => w.parent?.id === pai).map((w) => ({ id: w.id, z: caixaDe(w).z ?? 0 }));
    const nova = reordenar(irmaos, sel, ordem);
    return ws.map((w) => (nova.has(w.id) ? { ...w, placement: comoPlacement({ ...caixaDe(w), z: nova.get(w.id)! }) } : w));
  });
}

/** Widget novo no canvas: tamanho padrão de canvas da definição, na posição pedida, acima dos outros. */
export function newCanvasWidget(doc: Dashboard, def: AnyWidgetDefinition, id: string, at?: { x: number; y: number }): DashboardWidget {
  const { w, h } = def.defaultSize.canvas;
  const zMax = Math.max(0, ...widgetsOf(doc).filter((x) => !x.parent).map((x) => caixaDe(x).z ?? 0));
  const largura = doc.layout.width ?? 1920;
  const altura = doc.layout.height ?? 1080;
  const x = Math.max(0, Math.min(largura - w, Math.round(at?.x ?? (largura - w) / 2)));
  const y = Math.max(0, Math.min(altura - h, Math.round(at?.y ?? (altura - h) / 2)));
  return { id, type: def.type, typeVersion: def.typeVersion, placement: comoPlacement({ x, y, w, h, rotation: 0, z: zMax + 1 }), props: {} };
}
