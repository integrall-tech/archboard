// Conversão explícita entre grade e canvas (spec canvas-layout, "Conversão explícita entre modos"; RFC-003,
// seção 5.2). Funções puras sobre o documento; o comando troca o documento inteiro num só passo de desfazer.
// Dados, propriedades e estilo de cada widget ficam como estão; só o `placement` e o `layout` mudam.
import type { Dashboard, DashboardWidget, GridCell } from '../../modelo';
import type { Command } from '../comandos';
import { DEFAULT_BREAKPOINTS, DEFAULT_COLUMNS, DEFAULT_GAP, DEFAULT_ROW_HEIGHT } from '../../visualizador/grade';
import { caixaDe } from './comandos';

const ORDEM = ['lg', 'md', 'sm', 'xs'] as const;

/** Célula de referência da grade: a do `lg` ou, sem ela, a do maior breakpoint que houver. */
const celula = (w: DashboardWidget): GridCell | undefined => ORDEM.map((bp) => w.placement[bp]).find(Boolean);

/**
 * Grade → canvas, a partir do `lg`: a grade de 24 colunas ocupa a largura da tela, com o espaçamento e a
 * altura de linha ampliados na mesma proporção da largura do `lg` para a da tela. Filhos de estrutura viram
 * pixels relativos ao pai, pela mesma conta sobre a largura do pai.
 */
export function gradeParaCanvas(doc: Dashboard, tela: { width: number; height: number }): Dashboard {
  const colunas = doc.layout.columns ?? DEFAULT_COLUMNS;
  const k = tela.width / (doc.layout.breakpoints?.lg ?? DEFAULT_BREAKPOINTS.lg);
  const gap = (doc.layout.gap ?? DEFAULT_GAP) * k;
  const linha = (doc.layout.rowHeight ?? DEFAULT_ROW_HEIGHT) * k;
  const ws = doc.widgets ?? [];
  const larguraDe = new Map<string, number>();
  const pixels = (c: GridCell, largura: number) => {
    const col = (largura - gap * (colunas + 1)) / colunas;
    return {
      x: Math.round(gap + c.x * (col + gap)), y: Math.round(gap + c.y * (linha + gap)),
      w: Math.round(c.w * col + (c.w - 1) * gap), h: Math.round(c.h * linha + (c.h - 1) * gap),
    };
  };
  // Pais antes dos filhos: a largura do pai em pixels serve à grade interna dele.
  const resultado = new Map<string, DashboardWidget>();
  const visitar = (paiId: string | undefined, largura: number) => {
    ws.filter((w) => w.parent?.id === paiId).forEach((w, i) => {
      const c = celula(w) ?? { x: 0, y: 0, w: Math.min(6, colunas), h: 6 };
      const p = pixels(c, largura);
      larguraDe.set(w.id, p.w);
      resultado.set(w.id, { ...w, placement: { ...p, rotation: 0, z: i + 1 } as unknown as DashboardWidget['placement'] });
      visitar(w.id, p.w);
    });
  };
  visitar(undefined, tela.width);
  // Ordem da lista preservada; widget com pai inexistente fica onde estava, sem posição nova.
  const widgets = ws.map((w) => resultado.get(w.id) ?? w);
  return { ...doc, layout: { mode: 'canvas', width: tela.width, height: tela.height, fit: 'contain' }, widgets };
}

/**
 * Canvas → grade, só no `lg`: `x` e `w` em colunas de 24 sobre a largura da tela (ou do pai), `y` e `h` em
 * linhas da grade nova. Os outros breakpoints saem compactados do `lg` pelo visualizador. A rotação se perde
 * (a grade não gira), o que a ação avisa antes.
 */
export function canvasParaGrade(doc: Dashboard, grade: { columns?: number; rowHeight?: number; gap?: number } = {}): Dashboard {
  const colunas = grade.columns ?? DEFAULT_COLUMNS;
  const linhaBase = grade.rowHeight ?? DEFAULT_ROW_HEIGHT;
  const gapBase = grade.gap ?? DEFAULT_GAP;
  const largura = doc.layout.width ?? 1920;
  const k = largura / DEFAULT_BREAKPOINTS.lg;
  const passoY = (linhaBase + gapBase) * k;
  const ws = doc.widgets ?? [];
  const larguraDe = new Map<string, number>();
  const resultado = new Map<string, DashboardWidget>();
  const visitar = (paiId: string | undefined, larguraPai: number) => {
    const unidade = larguraPai / colunas;
    for (const w of ws.filter((x) => x.parent?.id === paiId)) {
      const c = caixaDe(w);
      const x = Math.max(0, Math.min(colunas - 1, Math.round(c.x / unidade)));
      const cell: GridCell = {
        x, y: Math.max(0, Math.round(c.y / passoY)),
        w: Math.max(1, Math.min(colunas - x, Math.round(c.w / unidade))), h: Math.max(1, Math.round((c.h + gapBase * k) / passoY)),
      };
      larguraDe.set(w.id, c.w);
      resultado.set(w.id, { ...w, placement: { lg: cell } });
      visitar(w.id, c.w);
    }
  };
  visitar(undefined, largura);
  const widgets = ws.map((w) => resultado.get(w.id) ?? w);
  return {
    ...doc,
    layout: { mode: 'grid', columns: colunas, rowHeight: linhaBase, gap: gapBase, breakpoints: { ...DEFAULT_BREAKPOINTS } },
    widgets,
  };
}

/** Troca o documento pelo convertido, num só passo de desfazer. */
export function converterModo(converter: (doc: Dashboard) => Dashboard, label = 'editor.comando.converter'): Command {
  let antes: Dashboard | undefined;
  return {
    label,
    apply: (doc) => { antes = doc; return converter(doc); },
    revert: (doc) => antes ?? doc,
  };
}
