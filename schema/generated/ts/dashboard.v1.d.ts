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
  /**
   * Ajuste da tela fixa na exibição: contain amplia sem cortar, cover cobre cortando, stretch estica.
   */
  fit?: "contain" | "cover" | "stretch";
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
  style?: WidgetStyle;
  locked?: boolean;
  hidden?: boolean;
  /**
   * Grupo que só aparece aberto por um nó popup do blueprint (RFC-004, seção 1.3).
   */
  popupOnly?: boolean;
  parent?: WidgetParent;
  interactions?: Interaction[];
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
 * Estilo por widget: cada chave só sobrescreve o que o painel define (RFC-003, seção 4.1).
 */
export interface WidgetStyle {
  background?: string;
  borderColor?: string;
  borderWidth?: number;
  radius?: number;
  padding?: number;
  textColor?: string;
  showTitle?: boolean;
  [k: string]: unknown;
}
/**
 * Widget pai de estrutura (tabs, container, group, carousel). O filho fica na grade interna do pai (ADR-022). Pai existente, de estrutura, sem ciclo, até 3 níveis e slot declarado são regras do núcleo.
 */
export interface WidgetParent {
  id: string;
  /**
   * Chave da aba (tabs) ou da página (carousel).
   */
  slot?: string;
  [k: string]: unknown;
}
/**
 * Filtro cruzado sem blueprint: o evento do widget grava o valor na variável (RFC-004, seção 1.2).
 */
export interface Interaction {
  event: string;
  variable: string;
  [k: string]: unknown;
}
/**
 * Interações por blueprint (RFC-004, seção 1.3; ADR-008): nós e ligações. Expressões na linguagem restrita (docs/referencia/linguagem-de-expressoes.md).
 */
export interface Blueprint {
  nodes?: BlueprintNode[];
  edges?: BlueprintEdge[];
  [k: string]: unknown;
}
/**
 * Nó do blueprint. A configuração depende de kind; o núcleo confere ao salvar e ao publicar.
 */
export interface BlueprintNode {
  id: string;
  kind: "widget" | "condition" | "transform" | "variable" | "timer" | "visibility" | "popup" | "navigate" | "stream";
  x: number;
  y: number;
  /**
   * widget e stream: id do widget.
   */
  ref?: string;
  /**
   * Expressão na linguagem restrita.
   */
  expr?: string;
  /**
   * variable: chave da variável global.
   */
  key?: string;
  /**
   * timer: intervalo, no mínimo data.min-refresh.
   */
  intervalSeconds?: number;
  /**
   * visibility: ids dos widgets.
   */
  targets?: string[];
  target?: BlueprintTarget;
  [k: string]: unknown;
}
/**
 * popup: grupo (popupOnly) ou painel por slot; navigate: rota do hospedeiro ou painel por slot.
 */
export interface BlueprintTarget {
  type: "group" | "dashboard" | "route";
  ref?: string;
  slot?: string;
  route?: string;
  params?: {
    /**
     * Expressão na linguagem restrita.
     */
    [k: string]: string;
  };
  variables?: {
    /**
     * Expressão na linguagem restrita.
     */
    [k: string]: string;
  };
  [k: string]: unknown;
}
/**
 * Ligação de uma porta de saída a uma porta de entrada: "nó:porta".
 */
export interface BlueprintEdge {
  from: string;
  to: string;
  [k: string]: unknown;
}
