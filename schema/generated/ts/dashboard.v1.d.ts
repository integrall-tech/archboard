/*
 * Gerado de schema/painel/dashboard.v1.schema.json por schema/gerar-tipos.mjs. Não edite à mão:
 * altere o esquema e rode "npm run gerar" em schema/.
 */

/**
 * Esquema canônico do painel, schemaVersion 1 (ADR-012, RFC-003 seção 2). Campos que o esquema não define são permitidos e preservados na gravação (ADR-012, item 5); por isso nenhum objeto declara additionalProperties false.
 */
export type Dashboard = {
  /**
   * Versão do formato. O núcleo migra na leitura e grava sempre na versão atual.
   */
  schemaVersion: 1;
  /**
   * Identificador do painel. Atribuído pelo servidor na criação; por isso não é obrigatório no documento.
   */
  id?: string;
  name: string;
  layout: Layout;
  theme?: Theme;
  refresh?: Refresh;
  variables?: Variable[];
  filters?: Filter[];
  widgets: Widget[];
  blueprint?: Blueprint;
  [k: string]: unknown;
};

/**
 * Modo de layout (ADR-004). Campos de grade valem com mode grid; de tela fixa, com mode canvas.
 */
export interface Layout {
  mode: "grid" | "canvas";
  columns?: number;
  rowHeight?: number;
  gap?: number;
  breakpoints?: Breakpoints;
  width?: number;
  height?: number;
  fit?: string;
  [k: string]: unknown;
}
/**
 * Larguras de quebra da grade, em pixels.
 */
export interface Breakpoints {
  lg?: number;
  md?: number;
  sm?: number;
  xs?: number;
  [k: string]: unknown;
}
export interface Theme {
  scheme?: "light" | "dark" | "inherit";
  palette?: string;
  /**
   * Fundo do painel. O formato é definido pelo pacote add-free-canvas; aqui é livre.
   */
  background?: unknown;
  [k: string]: unknown;
}
/**
 * Intervalo de atualização. O mínimo do tenant (data.min-refresh) é conferido na gravação pelo núcleo, não pelo esquema.
 */
export interface Refresh {
  intervalSeconds?: number;
  [k: string]: unknown;
}
export interface Variable {
  key: string;
  type: string;
  default?: unknown;
  [k: string]: unknown;
}
export interface Filter {
  id: string;
  variable: string;
  targets: string[];
  [k: string]: unknown;
}
export interface Widget {
  id: string;
  type: string;
  typeVersion: number;
  name?: string;
  placement: Placement;
  data?: WidgetData;
  /**
   * Propriedades do tipo de widget, versionadas por typeVersion (ADR-012).
   */
  props?: {
    [k: string]: unknown;
  };
  style?: {
    [k: string]: unknown;
  };
  locked?: boolean;
  hidden?: boolean;
  [k: string]: unknown;
}
/**
 * Posição do widget. Em grid, células por breakpoint; em canvas, pixels, rotação e empilhamento (ADR-004).
 */
export interface Placement {
  lg?: GridCell;
  md?: GridCell;
  sm?: GridCell;
  xs?: GridCell;
  x?: number;
  y?: number;
  w?: number;
  h?: number;
  rotation?: number;
  z?: number;
  [k: string]: unknown;
}
export interface GridCell {
  x: number;
  y: number;
  w: number;
  h: number;
  [k: string]: unknown;
}
/**
 * Ligação do widget a um dataset do catálogo. Só a chave e o mapeamento; nunca SQL, URL ou credencial (ADR-007).
 */
export interface WidgetData {
  dataset: string;
  params?: {
    [k: string]: unknown;
  };
  mapping?: {
    [k: string]: string;
  };
  [k: string]: unknown;
}
/**
 * Interações por blueprint. Nós e arestas são definidos pelo pacote add-blueprint; aqui só a estrutura.
 */
export interface Blueprint {
  nodes?: {
    [k: string]: unknown;
  }[];
  edges?: {
    [k: string]: unknown;
  }[];
  [k: string]: unknown;
}
