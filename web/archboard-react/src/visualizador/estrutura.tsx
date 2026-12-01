// Widgets de estrutura no visualizador (ADR-022; spec viewer, "Widgets de estrutura"): cada estrutura
// pede ao visualizador os filhos de um slot, que são desenhados numa grade interna com o breakpoint
// escolhido pela largura do pai.
import { createContext, useContext, type ReactNode } from 'react';
import { Responsive, useContainerWidth } from 'react-grid-layout';
import type { DashboardLayout, DashboardWidget } from '../modelo';
import { breakpointFor, buildGrid } from './grade';
import { useMeasure } from '../widget/medida';

export interface StructureContextValue {
  /** Filhos do widget no slot (sem slot: todos os filhos sem slot). */
  renderChildren: (parentId: string, slot?: string) => ReactNode;
}

const StructureContext = createContext<StructureContextValue | null>(null);
export const StructureProvider = StructureContext.Provider;

/** Para widgets de estrutura: desenha os filhos de um slot. Fora do visualizador, nada. */
export function useStructure(): StructureContextValue {
  return useContext(StructureContext) ?? { renderChildren: () => null };
}

const WidgetIdContext = createContext<string | null>(null);
export const WidgetIdProvider = WidgetIdContext.Provider;
/** Id do widget em desenho (o contrato de render não o traz; as estruturas precisam dele). */
export function useWidgetId(): string | null {
  return useContext(WidgetIdContext);
}

interface GradeProps {
  layout: DashboardLayout;
  items: readonly DashboardWidget[];
  renderItem: (w: DashboardWidget) => ReactNode;
  testId?: string;
}

interface GradeMedidaProps extends GradeProps {
  width: number;
  mounted: boolean;
  containerRef: React.Ref<HTMLDivElement>;
}

function GradeMedida({ layout, items, renderItem, testId, width, mounted, containerRef }: GradeMedidaProps) {
  const grid = buildGrid(layout, items);
  const breakpoint = breakpointFor(width, grid);
  return (
    // position relative: os itens da grade são absolutos; sem isto, o bloco que os contém é o <body> e um
    // contêiner com rolagem do hospedeiro (ou a prévia do editor) não os recorta.
    <div ref={containerRef} data-testid={testId} data-breakpoint={mounted ? breakpoint : ''} style={{ position: 'relative' }}>
      {mounted && width > 0 && (
        <Responsive width={width} breakpoint={breakpoint} breakpoints={grid.breakpoints} cols={grid.cols} layouts={grid.layouts}
          rowHeight={grid.rowHeight} margin={[grid.gap, grid.gap]} dragConfig={{ enabled: false }} resizeConfig={{ enabled: false }}>
          {items.map((w) => <div key={w.id}>{renderItem(w)}</div>)}
        </Responsive>
      )}
    </div>
  );
}

/** Grade do painel: largura da área do visualizador. */
export function Grade(props: GradeProps) {
  // Mede antes de montar: sem isso a grade nasce com a largura presumida (1280 px), no breakpoint
  // errado, e os widgets montam duas vezes.
  const { width, containerRef, mounted } = useContainerWidth({ measureBeforeMount: true });
  return <GradeMedida {...props} width={width} mounted={mounted} containerRef={containerRef} />;
}

/** Grade interna de uma estrutura: largura do pai, medida no próprio callback do ResizeObserver. */
export function GradeInterna(props: GradeProps) {
  const { ref, width } = useMeasure<HTMLDivElement>();
  return <GradeMedida {...props} width={width} mounted={width > 0} containerRef={ref} />;
}
