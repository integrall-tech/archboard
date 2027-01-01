// Widgets do catálogo da v1 (RFC-003, seções 4 e 4.1). O hospedeiro monta a lista que quiser
// (`[...builtinWidgets, ...proprios]`, RFC-001, seção 6).
import type { AnyWidgetDefinition } from './registro';
import { kpiCard } from '../widgets/indicadores/KpiCard';
import { counter } from '../widgets/indicadores/Counter';
import { gauge, ringProgress } from '../widgets/indicadores/progresso';
import { goalBar } from '../widgets/indicadores/BarraDeMeta';
import { chartWidgets } from '../widgets/graficos/graficos';
import { dataTable } from '../widgets/tabelas/DataTable';
import { ranking } from '../widgets/tabelas/Ranking';
import { pivotTable } from '../widgets/tabelas/Pivot';
import { dateTime, marquee, richText } from '../widgets/conteudo/conteudo';
import { image } from '../widgets/conteudo/Imagem';
import { iframe } from '../widgets/conteudo/Iframe';
import { choroplethBr } from '../widgets/mapa/Choropleth';
import { controlWidgets } from '../widgets/controles/controles';
import { structureWidgets } from '../widgets/estrutura/estrutura';
import { telaoWidgets } from '../widgets/telao/telao';

export const builtinWidgets: readonly AnyWidgetDefinition[] = Object.freeze([kpiCard, counter, gauge, ringProgress, goalBar, ...chartWidgets, dataTable, ranking, pivotTable, richText, image, dateTime, marquee, iframe, choroplethBr, ...controlWidgets, ...structureWidgets, ...telaoWidgets]);
