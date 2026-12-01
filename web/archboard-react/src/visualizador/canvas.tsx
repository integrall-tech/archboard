// Canvas livre no visualizador (ADR-004; spec canvas-layout, "Modo de layout em canvas livre" e "Exibição em
// tela cheia"). A tela tem tamanho fixo em pixels e é escalada para caber na área com o ajuste do painel; os
// widgets ficam em posição absoluta, com rotação e camada. Filhos de estrutura ficam em pixels relativos ao
// pai (ADR-022, item 7).
import { useCallback, useEffect, useState, type CSSProperties, type ReactNode } from 'react';
import type { DashboardLayout, DashboardWidget } from '../modelo';
import { useMeasure } from '../widget/medida';

export type Ajuste = 'contain' | 'cover' | 'stretch';

/** Tamanho padrão da tela quando o painel não informa (ADR-004). */
export const TELA_PADRAO = { width: 1920, height: 1080 } as const;

/** Escala horizontal e vertical da tela na área. Sem altura conhecida (0), vale a largura. */
export function escala(ajuste: Ajuste, tela: { width: number; height: number }, area: { width: number; height: number }) {
  const sx = area.width / tela.width;
  if (area.height <= 0) return { sx, sy: sx };
  const sy = area.height / tela.height;
  if (ajuste === 'stretch') return { sx, sy };
  const s = ajuste === 'cover' ? Math.max(sx, sy) : Math.min(sx, sy);
  return { sx: s, sy: s };
}

/** Widgets que o canvas desenha: não ocultos e com posição em pixels. */
export function canvasWidgets(widgets: readonly DashboardWidget[]): DashboardWidget[] {
  return widgets.filter((w) => !w.hidden && typeof (w.placement as { x?: unknown } | undefined)?.x === 'number');
}

/** Posição de canvas do widget: pixels, rotação e camada. */
export function canvasItemStyle(w: DashboardWidget): CSSProperties {
  const p = (w.placement ?? {}) as { x?: number; y?: number; w?: number; h?: number; rotation?: number; z?: number };
  return {
    position: 'absolute', left: p.x ?? 0, top: p.y ?? 0, width: p.w ?? 100, height: p.h ?? 100,
    zIndex: p.z ?? 0, transform: p.rotation ? `rotate(${p.rotation}deg)` : undefined, transformOrigin: 'center',
  };
}

/** Fundo do painel ou do `backdrop`: uma cor ou um gradiente linear (RFC-003, seção 6). */
export function fundoCss(fundo: unknown): string | undefined {
  if (typeof fundo === 'string' && fundo) return fundo;
  if (fundo && typeof fundo === 'object') {
    const g = fundo as { type?: string; angle?: number; stops?: unknown[] };
    const cores = (g.stops ?? []).filter((c): c is string => typeof c === 'string' && c.length > 0);
    if (g.type === 'linear' && cores.length >= 2) return `linear-gradient(${g.angle ?? 180}deg, ${cores.join(', ')})`;
    if (cores.length === 1) return cores[0];
  }
  return undefined;
}

interface TelaProps {
  layout: DashboardLayout;
  items: readonly DashboardWidget[];
  renderItem: (w: DashboardWidget) => ReactNode;
  /** Fundo da tela (cor ou gradiente). */
  background?: string;
  /** Ocupar a altura do contêiner (exibição); sem isso, a altura acompanha a largura. */
  preencherAltura?: boolean;
  testId?: string;
}

/** Tela fixa escalada: a área é medida, e a tela, com o tamanho do painel, é ampliada ou reduzida dentro dela. */
export function TelaFixa({ layout, items, renderItem, background, preencherAltura = false, testId }: TelaProps) {
  const { ref: medir, width, height } = useMeasure<HTMLDivElement>();
  const [no, setNo] = useState<HTMLDivElement | null>(null);
  const ref = useCallback((n: HTMLDivElement | null) => { medir(n); setNo(n); }, [medir]);
  const visivel = useAlturaDaJanela(no);
  const tela = { width: layout.width ?? TELA_PADRAO.width, height: layout.height ?? TELA_PADRAO.height };
  const ajuste = (['contain', 'cover', 'stretch'].includes(String(layout.fit)) ? layout.fit : 'contain') as Ajuste;
  // Em tela cheia, a altura do contêiner; fora dela, o que cabe na janela abaixo do topo da tela, para o
  // telão aparecer inteiro sem rolar a página (contain).
  const areaAltura = preencherAltura ? height : visivel;
  const { sx, sy } = escala(ajuste, tela, { width, height: areaAltura });
  const alturaVisivel = preencherAltura ? '100%' : Math.min(tela.height * sy, areaAltura > 0 ? areaAltura : Infinity);
  return (
    <div ref={ref} data-testid={testId} data-mode="canvas" data-fit={ajuste}
      style={{ position: 'relative', width: '100%', height: alturaVisivel, overflow: 'hidden' }}>
      {width > 0 && (
        <div data-canvas-stage style={{
          position: 'absolute', width: tela.width, height: tela.height, background,
          // contain centraliza; cover corta pelo centro; stretch ocupa tudo.
          left: (width - tela.width * sx) / 2, top: preencherAltura ? (height - tela.height * sy) / 2 : Math.min(0, (areaAltura - tela.height * sy) / 2),
          transform: `scale(${sx}, ${sy})`, transformOrigin: 'top left',
        }}>
          {items.map((w) => <div key={w.id} data-canvas-item={w.id} style={canvasItemStyle(w)}>{renderItem(w)}</div>)}
        </div>
      )}
    </div>
  );
}

/** Altura mínima da área do telão fora da tela cheia, para janelas muito baixas. */
export const ALTURA_MINIMA_TELA = 240;

/** Altura da janela abaixo do topo do elemento; refeita ao redimensionar. */
function useAlturaDaJanela(no: HTMLElement | null): number {
  const [altura, setAltura] = useState(0);
  useEffect(() => {
    if (!no) return undefined;
    const medir = () => {
      const topo = no.getBoundingClientRect().top + window.scrollY;
      setAltura(Math.max(ALTURA_MINIMA_TELA, Math.floor(window.innerHeight - topo - 8)));
    };
    medir();
    window.addEventListener('resize', medir);
    return () => window.removeEventListener('resize', medir);
  }, [no]);
  return altura;
}

/** Filhos de uma estrutura no canvas: posição relativa ao canto do pai, sem escala própria. */
export function CanvasInterno({ items, renderItem, testId }: { items: readonly DashboardWidget[]; renderItem: (w: DashboardWidget) => ReactNode; testId?: string }) {
  return (
    <div data-testid={testId} style={{ position: 'relative', width: '100%', height: '100%' }}>
      {items.map((w) => <div key={w.id} data-canvas-item={w.id} style={canvasItemStyle(w)}>{renderItem(w)}</div>)}
    </div>
  );
}

/** Tempo parado até o cursor sumir na exibição (spec canvas-layout, "Exibição em tela cheia"). */
export const CURSOR_PARADO_MS = 3000;

/** Esconde o cursor parado enquanto `ativo`; mover o mouse o traz de volta. */
export function useCursorOculto(ativo: boolean): boolean {
  const [oculto, setOculto] = useState(false);
  useEffect(() => {
    if (!ativo) { setOculto(false); return undefined; }
    let timer = setTimeout(() => setOculto(true), CURSOR_PARADO_MS);
    const mover = () => {
      setOculto(false);
      clearTimeout(timer);
      timer = setTimeout(() => setOculto(true), CURSOR_PARADO_MS);
    };
    window.addEventListener('pointermove', mover);
    return () => { clearTimeout(timer); window.removeEventListener('pointermove', mover); };
  }, [ativo]);
  return oculto;
}

/** Tela cheia do elemento, quando o navegador permite; reflete a saída por Esc. */
export function useTelaCheia(alvo: React.RefObject<HTMLElement | null>) {
  const [ativa, setAtiva] = useState(false);
  useEffect(() => {
    const mudou = () => setAtiva(document.fullscreenElement != null && document.fullscreenElement === alvo.current);
    document.addEventListener('fullscreenchange', mudou);
    return () => document.removeEventListener('fullscreenchange', mudou);
  }, [alvo]);
  const alternar = async () => {
    if (document.fullscreenElement) await document.exitFullscreen?.();
    else await alvo.current?.requestFullscreen?.();
  };
  return { ativa, alternar, disponivel: typeof document !== 'undefined' && document.fullscreenEnabled === true };
}
