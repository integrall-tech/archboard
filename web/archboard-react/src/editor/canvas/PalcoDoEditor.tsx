// Palco do editor em canvas livre (add-free-canvas, grupo 2; RFC-003, seção 5.2). Traduz ponteiro e teclado
// para a geometria do motor (geometria.ts) e grava cada gesto como um único comando (comandos.ts).
//
// Desempenho (spec canvas-layout, "Desempenho com muitos widgets"): durante o gesto, o React não redesenha o
// palco. O widget em movimento, a moldura de seleção, as alças e as guias mudam direto no DOM; o documento
// muda uma vez, ao soltar, e o React desenha de novo a partir dele.
import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, type CSSProperties, type ReactNode } from 'react';
import type { Dashboard, DashboardWidget } from '../../modelo';
import type { EditorStore } from '../store';
import { typing } from '../atalhos';
import { canvasItemStyle } from '../../visualizador/canvas';
import { caixaDe, agruparWidgets, desagruparWidget, reordenarCamadas, setCanvasPlacements } from './comandos';
import {
  ALCAS, encaixar, envolvente, girar, intersecta, redimensionar, uniao, type Caixa, type Guia, type Retangulo,
} from './geometria';

/** Limites do zoom (RFC-003, seção 5.2). */
export const ZOOM_MIN = 0.1;
export const ZOOM_MAX = 4;
/** Espessura das réguas, em pixels da janela. */
export const REGUA = 20;

export interface PalcoProps {
  doc: Dashboard;
  store: EditorStore;
  selection: readonly string[];
  /** Conteúdo de cada widget (o mesmo da grade, sem a moldura de seleção). */
  renderItem: (w: DashboardWidget) => ReactNode;
  /** Distância de encaixe (`layout.canvas.snap`). */
  snap: number;
  /** Cor das guias e das alças. */
  accent: string;
  /** Fundo da tela (cor ou gradiente). */
  background: string;
  /** Soltar um tipo da biblioteca no ponto da tela. */
  onDropType: (type: string, at: { x: number; y: number }) => void;
  /** Biblioteca: tipo em arrasto (o mesmo objeto da grade). */
  drag: { type: string | null };
  /** Id novo para o grupo criado por Ctrl/Cmd + G. */
  novoGrupoId: () => string;
  /** Zoom atual e quem o muda (o rodapé mostra). */
  zoom: number;
  onZoom: (z: number) => void;
}

type Gesto =
  | { tipo: 'mover'; ids: string[]; x0: number; y0: number; inicio: Map<string, Caixa>; alt: boolean }
  | { tipo: 'redimensionar'; id: string; alca: string; x0: number; y0: number; inicio: Caixa }
  | { tipo: 'girar'; id: string; inicio: Caixa }
  | { tipo: 'area'; x0: number; y0: number; x1: number; y1: number; somar: boolean }
  | { tipo: 'panoramica'; x0: number; y0: number; sl: number; st: number };

const clampZoom = (z: number) => Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, Math.round(z * 100) / 100));

export function PalcoDoEditor({ doc, store, selection, renderItem, snap, accent, background, onDropType, drag, novoGrupoId, zoom, onZoom }: PalcoProps) {
  const tela = { w: doc.layout.width ?? 1920, h: doc.layout.height ?? 1080 };
  const widgets = doc.widgets ?? [];
  // Edição dentro de um grupo (duplo clique): os irmãos editáveis são os filhos dele, com posição relativa.
  const [escopo, setEscopo] = useState<string | null>(null);
  const pai = escopo ? widgets.find((w) => w.id === escopo) : undefined;
  const origem = pai ? caixaDe(pai) : { x: 0, y: 0 };
  const editaveis = useMemo(() => widgets.filter((w) => (w.parent?.id ?? null) === escopo && !w.hidden), [widgets, escopo]);
  const topo = useMemo(() => widgets.filter((w) => !w.parent && !w.hidden), [widgets]);
  const selecionados = useMemo(() => new Set(selection), [selection]);

  const viewport = useRef<HTMLDivElement>(null);
  const palco = useRef<HTMLDivElement>(null);
  const gesto = useRef<Gesto | null>(null);
  const espaco = useRef(false);
  // Gesto fora do estado do React: a cada movimento, o widget, a moldura de seleção, as alças e as guias mudam
  // direto no DOM, sem redesenhar o palco. Redesenhar a cada movimento faz o navegador repintar e remontar as
  // camadas de todos os widgets, e o arrasto perde quadros com muitos widgets (tarefa 6.3). O React desenha de
  // novo no fim do gesto, com o documento já gravado.
  const emGesto = useRef<Map<string, Caixa> | null>(null);
  const camadaDeGuias = useRef<HTMLDivElement>(null);
  const setGuias = (novas: Guia[]) => {
    const camada = camadaDeGuias.current;
    if (camada) desenharGuias(camada, novas, zoom, accent);
  };
  const [area, setArea] = useState<Retangulo | null>(null);

  // Ajustar à janela na abertura.
  useLayoutEffect(() => {
    const v = viewport.current;
    if (!v || v.clientWidth === 0) return;
    onZoom(clampZoom(Math.min((v.clientWidth - REGUA - 32) / tela.w, (v.clientHeight - REGUA - 32) / tela.h)));
    // Só na abertura e ao trocar o tamanho da tela.
  }, [tela.w, tela.h]);

  /** Ponto da janela em coordenadas da tela (antes do zoom). */
  const paraTela = useCallback((clientX: number, clientY: number) => {
    const r = palco.current!.getBoundingClientRect();
    return { x: (clientX - r.left) / zoom, y: (clientY - r.top) / zoom };
  }, [zoom]);

  /** Caixa do widget editável em coordenadas da tela (somando a origem do grupo em edição). */
  const naTela = useCallback((c: Caixa): Caixa => ({ ...c, x: c.x + origem.x, y: c.y + origem.y }), [origem.x, origem.y]);

  /**
   * Posição provisória do widget em gesto, sem passar pelo React: o invólucro do widget, a moldura de seleção,
   * as alças e, no grupo em edição, a camada que recebe o ponteiro.
   */
  const mostrar = (id: string, c: Caixa) => {
    emGesto.current = new Map(emGesto.current ?? []).set(id, c);
    const raiz = palco.current;
    if (!raiz) return;
    const sel = CSS.escape(id);
    const item = raiz.querySelector<HTMLElement>(`[data-canvas-item="${sel}"]`);
    if (item) aplicarCaixa(item, c);
    const naTelaC = naTela(c);
    raiz.querySelectorAll<HTMLElement>(`[data-canvas-selecao="${sel}"], [data-canvas-alcas="${sel}"], [data-canvas-alvo="${sel}"]`)
      .forEach((el) => aplicarCaixa(el, naTelaC));
  };

  const iniciar = (e: React.PointerEvent, g: Gesto) => {
    gesto.current = g;
    (e.currentTarget as HTMLElement).setPointerCapture?.(e.pointerId);
    e.stopPropagation();
    e.preventDefault();
  };

  const aoPressionarWidget = (e: React.PointerEvent, w: DashboardWidget) => {
    if (e.button !== 0 || espaco.current) return;
    // Camada bloqueada: clicar não seleciona; segue para a área de seleção (spec canvas-layout).
    if (w.locked) return;
    const somar = e.shiftKey || e.metaKey || e.ctrlKey;
    let ids = selection.includes(w.id) ? [...selection] : [w.id];
    if (somar) ids = selection.includes(w.id) ? selection.filter((x) => x !== w.id) : [...selection, w.id];
    store.select(ids);
    const movidos = editaveis.filter((x) => ids.includes(x.id) && !x.locked);
    if (movidos.length === 0) return;
    const { x, y } = paraTela(e.clientX, e.clientY);
    iniciar(e, { tipo: 'mover', ids: movidos.map((m) => m.id), x0: x, y0: y, inicio: new Map(movidos.map((m) => [m.id, caixaDe(m)])), alt: e.altKey });
  };

  const aoPressionarFundo = (e: React.PointerEvent) => {
    const v = viewport.current!;
    if (e.button === 1 || espaco.current) {
      iniciar(e, { tipo: 'panoramica', x0: e.clientX, y0: e.clientY, sl: v.scrollLeft, st: v.scrollTop });
      return;
    }
    if (e.button !== 0) return;
    const { x, y } = paraTela(e.clientX, e.clientY);
    iniciar(e, { tipo: 'area', x0: x, y0: y, x1: x, y1: y, somar: e.shiftKey || e.metaKey || e.ctrlKey });
  };

  const aoMover = (e: React.PointerEvent) => {
    const g = gesto.current;
    if (!g) return;
    if (g.tipo === 'panoramica') {
      viewport.current!.scrollLeft = g.sl - (e.clientX - g.x0);
      viewport.current!.scrollTop = g.st - (e.clientY - g.y0);
      return;
    }
    const p = paraTela(e.clientX, e.clientY);
    if (g.tipo === 'area') {
      g.x1 = p.x;
      g.y1 = p.y;
      setArea({ x: Math.min(g.x0, g.x1), y: Math.min(g.y0, g.y1), w: Math.abs(g.x1 - g.x0), h: Math.abs(g.y1 - g.y0) });
      return;
    }
    if (g.tipo === 'mover') {
      let dx = Math.round(p.x - g.x0);
      let dy = Math.round(p.y - g.y0);
      const movidas = [...g.inicio.values()].map((c) => envolvente(naTela({ ...c, x: c.x + dx, y: c.y + dy })));
      let novasGuias: Guia[] = [];
      // Alt (Option) desliga o encaixe (spec canvas-layout, "Encaixe desligado").
      if (!e.altKey) {
        const outros = topo.concat(editaveis.filter((w) => w.parent)).filter((w) => !g.inicio.has(w.id) && w.id !== escopo)
          .map((w) => envolvente(w.parent ? naTela(caixaDe(w)) : caixaDe(w)));
        const enc = encaixar(uniao(movidas), outros, tela, snap);
        dx += Math.round(enc.dx);
        dy += Math.round(enc.dy);
        novasGuias = enc.guias;
      }
      const novas = new Map([...g.inicio].map(([id, c]) => [id, { ...c, x: c.x + dx, y: c.y + dy }]));
      novas.forEach((c, id) => mostrar(id, c));
      setGuias(novasGuias);
      return;
    }
    if (g.tipo === 'redimensionar') {
      const c = redimensionar(g.inicio, ALCAS[g.alca]!, p.x - g.x0, p.y - g.y0, { proporcional: e.shiftKey, minW: 8, minH: 8 });
      mostrar(g.id, c);
      return;
    }
    if (g.tipo === 'girar') {
      const c = { ...g.inicio, rotation: girar(naTela(g.inicio), p.x, p.y, e.shiftKey) };
      mostrar(g.id, c);
    }
  };

  const aoSoltar = () => {
    const g = gesto.current;
    gesto.current = null;
    setGuias([]);
    if (!g) return;
    if (g.tipo === 'area') {
      setArea(null);
      const r = { x: Math.min(g.x0, g.x1), y: Math.min(g.y0, g.y1), w: Math.abs(g.x1 - g.x0), h: Math.abs(g.y1 - g.y0) };
      // Clique sem arrastar no fundo: limpa a seleção (e sai do grupo em edição).
      if (r.w < 2 && r.h < 2) {
        if (!g.somar) store.select([]);
        return;
      }
      const tocados = editaveis.filter((w) => !w.locked && intersecta(r, envolvente(naTela(caixaDe(w))))).map((w) => w.id);
      store.select(g.somar ? [...new Set([...selection, ...tocados])] : tocados);
      return;
    }
    const final = emGesto.current;
    emGesto.current = null;
    if (!final || g.tipo === 'panoramica') return;
    const mudou = [...final].some(([id, c]) => {
      const antes = 'inicio' in g && g.inicio instanceof Map ? g.inicio.get(id) : (g as { inicio: Caixa }).inicio;
      return !antes || antes.x !== c.x || antes.y !== c.y || antes.w !== c.w || antes.h !== c.h || antes.rotation !== c.rotation;
    });
    if (mudou) {
      const rotulo = g.tipo === 'mover' ? 'editor.comando.mover' : g.tipo === 'girar' ? 'editor.comando.girar' : 'editor.comando.redimensionar';
      store.execute(setCanvasPlacements(final, rotulo));
    }
  };

  // Teclado do canvas (RFC-003, seção 5.2): setas, agrupar, camadas, Esc sai do grupo, espaço para panorâmica.
  useEffect(() => {
    const baixo = (e: KeyboardEvent) => {
      if (typing(e.target)) return;
      const mod = e.ctrlKey || e.metaKey;
      if (e.key === ' ') { espaco.current = true; if (e.target === document.body) e.preventDefault(); return; }
      const sel = editaveis.filter((w) => selection.includes(w.id) && !w.locked);
      const setas: Record<string, [number, number]> = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] };
      if (setas[e.key] && sel.length > 0) {
        e.preventDefault();
        const passo = e.shiftKey ? 10 : 1;
        const [dx, dy] = setas[e.key]!;
        store.execute(setCanvasPlacements(new Map(sel.map((w) => { const c = caixaDe(w); return [w.id, { ...c, x: c.x + dx * passo, y: c.y + dy * passo }]; }))));
        return;
      }
      if (mod && e.key.toLowerCase() === 'g') {
        e.preventDefault();
        if (e.shiftKey) {
          const grupos = sel.filter((w) => w.type === 'group');
          grupos.forEach((g) => store.execute(desagruparWidget(g.id)));
          if (grupos.length) store.select([]);
        } else if (sel.length >= 2) {
          const id = novoGrupoId();
          store.execute(agruparWidgets(sel.map((w) => w.id), id));
          store.select([id]);
        }
        return;
      }
      if ((e.key === ']' || e.key === '[') && sel.length > 0) {
        e.preventDefault();
        const ordem = e.key === ']' ? (mod ? 'topo' : 'frente') : (mod ? 'fundo' : 'tras');
        store.execute(reordenarCamadas(sel.map((w) => w.id), ordem));
        return;
      }
      if (e.key === 'Escape' && escopo) {
        // Sai do grupo, selecionando-o.
        store.select([escopo]);
        setEscopo(null);
      }
    };
    const cima = (e: KeyboardEvent) => { if (e.key === ' ') espaco.current = false; };
    window.addEventListener('keydown', baixo);
    window.addEventListener('keyup', cima);
    return () => { window.removeEventListener('keydown', baixo); window.removeEventListener('keyup', cima); };
  }, [editaveis, selection, store, escopo, novoGrupoId]);

  // Ctrl/Cmd + roda: zoom em torno do ponteiro.
  const aoRolar = (e: React.WheelEvent) => {
    if (!(e.ctrlKey || e.metaKey)) return;
    e.preventDefault();
    const v = viewport.current!;
    const antes = paraTela(e.clientX, e.clientY);
    const z = clampZoom(zoom * (e.deltaY < 0 ? 1.1 : 1 / 1.1));
    onZoom(z);
    requestAnimationFrame(() => {
      const r = palco.current!.getBoundingClientRect();
      v.scrollLeft += r.left + antes.x * z - e.clientX;
      v.scrollTop += r.top + antes.y * z - e.clientY;
    });
  };

  const caixaAtual = (w: DashboardWidget) => emGesto.current?.get(w.id) ?? caixaDe(w);
  // Funções estáveis para os itens memorizados: a última versão dos manipuladores fica numa referência.
  const pressionar = useRef(aoPressionarWidget);
  pressionar.current = aoPressionarWidget;
  const aoPressionarRef = useCallback((e: React.PointerEvent, w: DashboardWidget) => pressionar.current(e, w), []);
  const entrarRef = useCallback((w: DashboardWidget) => { setEscopo(w.id); store.select([]); }, [store]);
  const umSo = selection.length === 1 ? editaveis.find((w) => w.id === selection[0]) : undefined;
  const selVisiveis = editaveis.filter((w) => selecionados.has(w.id));

  return (
    <div ref={viewport} data-testid="canvas-viewport" onWheel={aoRolar}
      style={{ position: 'relative', overflow: 'auto', height: '100%', background: 'var(--mantine-color-default-hover)', cursor: espaco.current ? 'grab' : undefined }}
      onDragOver={(e) => { if (drag.type) { e.preventDefault(); e.dataTransfer.dropEffect = 'copy'; } }}
      onDrop={(e) => {
        const type = drag.type ?? e.dataTransfer.getData('text/plain');
        if (!type) return;
        e.preventDefault();
        onDropType(type, paraTela(e.clientX, e.clientY));
      }}>
      <Reguas zoom={zoom} tela={tela} />
      <div style={{ position: 'relative', padding: `${REGUA + 16}px 16px 16px ${REGUA + 16}px`, width: 'max-content' }}
        onPointerDown={aoPressionarFundo} onPointerMove={aoMover} onPointerUp={aoSoltar} onPointerCancel={aoSoltar}>
        {/* A tela: tamanho real, ampliada pelo zoom. */}
        <div style={{ width: tela.w * zoom, height: tela.h * zoom, position: 'relative' }}>
          <div ref={palco} data-testid="canvas-stage" data-zoom={zoom}
            style={{ position: 'absolute', left: 0, top: 0, width: tela.w, height: tela.h, background, transform: `scale(${zoom})`,
              transformOrigin: 'top left', boxShadow: '0 0 0 1px var(--mantine-color-default-border)' }}>
            {topo.map((w) => (
              <ItemDoPalco key={w.id} w={w} renderItem={renderItem}
                onPointerDown={escopo ? undefined : aoPressionarRef}
                onEntrar={w.type === 'group' && !escopo ? entrarRef : undefined} />
            ))}
            {/* No grupo em edição, os filhos recebem o ponteiro por uma camada por cima, na posição deles. */}
            {escopo && editaveis.map((w) => {
              const c = naTela(caixaAtual(w));
              return <div key={w.id} data-canvas-alvo={w.id} onPointerDown={(e) => aoPressionarWidget(e, w)}
                style={{ ...canvasItemStyle({ ...w, placement: c } as unknown as DashboardWidget), zIndex: 10000 }} />;
            })}
            {pai && <div aria-hidden style={{ position: 'absolute', left: origem.x, top: origem.y, width: caixaDe(pai).w, height: caixaDe(pai).h,
              outline: `${1.5 / zoom}px dashed ${accent}`, pointerEvents: 'none', zIndex: 10001 }} />}
            <Selecao caixas={selVisiveis.map((w) => ({ id: w.id, c: naTela(caixaAtual(w)) }))} zoom={zoom} accent={accent}
              alcas={umSo && !umSo.locked ? { id: umSo.id, c: naTela(caixaAtual(umSo)) } : undefined}
              onAlca={(e, alca) => {
                if (!umSo) return;
                const p = paraTela(e.clientX, e.clientY);
                if (alca === 'girar') iniciar(e, { tipo: 'girar', id: umSo.id, inicio: caixaDe(umSo) });
                else iniciar(e, { tipo: 'redimensionar', id: umSo.id, alca, x0: p.x, y0: p.y, inicio: caixaDe(umSo) });
              }} />
            {/* Guias de encaixe: desenhadas durante o gesto por desenharGuias. */}
            <div ref={camadaDeGuias} aria-hidden data-canvas-guias="" style={{ position: 'absolute', inset: 0, pointerEvents: 'none', zIndex: 10004 }} />
            {area && <div data-testid="canvas-marquee" style={{ position: 'absolute', left: area.x, top: area.y, width: area.w, height: area.h,
              border: `${1 / zoom}px solid ${accent}`, background: `${accent}22`, pointerEvents: 'none', zIndex: 10003 }} />}
          </div>
        </div>
      </div>
    </div>
  );
}

/**
 * Um widget no palco. Memorizado: num gesto, o palco escreve a posição provisória direto no DOM, e os outros
 * widgets não são redesenhados. A posição que o React escreve é sempre a do documento.
 */
const ItemDoPalco = memo(function ItemDoPalco({ w, renderItem, onPointerDown, onEntrar }: {
  w: DashboardWidget;
  renderItem: (w: DashboardWidget) => ReactNode;
  onPointerDown?: (e: React.PointerEvent, w: DashboardWidget) => void;
  onEntrar?: (w: DashboardWidget) => void;
}) {
  return (
    <div data-canvas-item={w.id} data-locked={w.locked || undefined} style={canvasItemStyle(w)}
      onPointerDown={onPointerDown ? (e) => onPointerDown(e, w) : undefined}
      onDoubleClick={onEntrar ? () => onEntrar(w) : undefined}>
      {renderItem(w)}
    </div>
  );
});

const TAMANHO_ALCA = 10;

function Selecao({ caixas, zoom, accent, alcas, onAlca }: {
  caixas: { id: string; c: Caixa }[]; zoom: number; accent: string; alcas?: { id: string; c: Caixa }; onAlca: (e: React.PointerEvent, alca: string) => void;
}) {
  const borda = 1.5 / zoom;
  const t = TAMANHO_ALCA / zoom;
  return (
    <>
      {caixas.map(({ id, c }) => (
        <div key={id} aria-hidden data-canvas-selecao={id} style={{ ...caixaCss(c), outline: `${borda}px solid ${accent}`, pointerEvents: 'none', zIndex: 10002 }} />
      ))}
      {alcas && (
        <div aria-hidden data-canvas-alcas={alcas.id} style={{ ...caixaCss(alcas.c), pointerEvents: 'none', zIndex: 10002 }}>
          {Object.keys(ALCAS).map((nome) => {
            const a = ALCAS[nome]!;
            return <div key={nome} data-alca={nome} onPointerDown={(e) => onAlca(e, nome)}
              style={{ position: 'absolute', width: t, height: t, left: `calc(${(a.sx + 1) * 50}% - ${t / 2}px)`, top: `calc(${(a.sy + 1) * 50}% - ${t / 2}px)`,
                background: '#fff', border: `${borda}px solid ${accent}`, borderRadius: 2, pointerEvents: 'auto', cursor: `${nome}-resize` }} />;
          })}
          <div data-alca="girar" onPointerDown={(e) => onAlca(e, 'girar')}
            style={{ position: 'absolute', width: t, height: t, left: `calc(50% - ${t / 2}px)`, top: -4 * t, borderRadius: '50%',
              background: '#fff', border: `${borda}px solid ${accent}`, pointerEvents: 'auto', cursor: 'grab' }} />
        </div>
      )}
    </>
  );
}

/** Escreve a caixa (posição, tamanho e rotação) no estilo do elemento, como o React escreveria. */
function aplicarCaixa(el: HTMLElement, c: Caixa) {
  el.style.left = `${c.x}px`;
  el.style.top = `${c.y}px`;
  el.style.width = `${c.w}px`;
  el.style.height = `${c.h}px`;
  el.style.transform = c.rotation ? `rotate(${c.rotation}deg)` : '';
}

const caixaCss = (c: Caixa): CSSProperties => ({
  position: 'absolute', left: c.x, top: c.y, width: c.w, height: c.h,
  transform: c.rotation ? `rotate(${c.rotation}deg)` : undefined, transformOrigin: 'center',
});

/** Desenha as guias na camada delas, com os atributos que os testes leem (`data-canvas-guia`, `data-tipo`). */
function desenharGuias(camada: HTMLElement, guias: Guia[], zoom: number, accent: string) {
  const esp = 1 / zoom;
  const nos = guias.map((guia) => {
    const el = document.createElement('div');
    el.dataset.canvasGuia = guia.eixo;
    el.dataset.tipo = guia.tipo;
    const s = el.style;
    s.position = 'absolute';
    s.background = guia.tipo === 'espaco' ? '#e8590c' : accent;
    if (guia.eixo === 'x') {
      s.left = `${guia.pos - esp / 2}px`; s.top = `${guia.de}px`; s.width = `${esp}px`; s.height = `${guia.ate - guia.de}px`;
    } else {
      s.top = `${guia.pos - esp / 2}px`; s.left = `${guia.de}px`; s.height = `${esp}px`; s.width = `${guia.ate - guia.de}px`;
    }
    return el;
  });
  camada.replaceChildren(...nos);
}

/** Réguas em pixels da tela, com marcas a cada 100 (ou 500, com zoom pequeno). */
function Reguas({ zoom, tela }: { zoom: number; tela: { w: number; h: number } }) {
  const passo = zoom < 0.25 ? 500 : zoom < 0.6 ? 200 : 100;
  const marcas = (n: number) => Array.from({ length: Math.floor(n / passo) + 1 }, (_, i) => i * passo);
  const base: CSSProperties = { position: 'sticky', zIndex: 2, background: 'var(--mantine-color-body)', fontSize: 9, color: 'var(--mantine-color-dimmed)' };
  return (
    <div aria-hidden data-testid="canvas-rulers" style={{ position: 'sticky', top: 0, left: 0, height: 0, zIndex: 3 }}>
      <div style={{ ...base, top: 0, height: REGUA, width: tela.w * zoom + REGUA + 32, borderBottom: '1px solid var(--mantine-color-default-border)' }}>
        {marcas(tela.w).map((m) => (
          <span key={m} style={{ position: 'absolute', left: REGUA + 16 + m * zoom, bottom: 0, height: 6, borderLeft: '1px solid currentColor', paddingLeft: 2, lineHeight: '6px' }}>
            <span style={{ position: 'absolute', bottom: 6, left: 2 }}>{m}</span>
          </span>
        ))}
      </div>
      <div style={{ ...base, position: 'absolute', top: 0, left: 0, width: REGUA, height: tela.h * zoom + REGUA + 32, borderRight: '1px solid var(--mantine-color-default-border)' }}>
        {marcas(tela.h).map((m) => (
          <span key={m} style={{ position: 'absolute', top: REGUA + 16 + m * zoom, right: 0, width: 6, borderTop: '1px solid currentColor' }}>
            <span style={{ position: 'absolute', right: 7, top: -6, writingMode: 'vertical-rl', transform: 'rotate(180deg)' }}>{m}</span>
          </span>
        ))}
      </div>
    </div>
  );
}
