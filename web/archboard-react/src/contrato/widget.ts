// Contrato único de widget (RFC-003, seção 3). Os widgets do catálogo e os do hospedeiro entram pelo
// mesmo contrato e são exibidos do mesmo jeito.
import type { ComponentType } from 'react';

/**
 * Texto para a pessoa. Uma chave de mensagem (widgets do catálogo, cujos textos estão nos pacotes de
 * idioma) ou os textos por idioma (widget de terceiro que não registra mensagens).
 */
export type I18nText = string | Readonly<Record<string, string>>;

export type WidgetCategory = 'indicator' | 'chart' | 'table' | 'content' | 'control' | 'structure' | 'screen' | 'map';

export interface Size {
  w: number;
  h: number;
}

/** Papéis de campo que o widget espera dos dados (ex.: dimensão e medida de um gráfico de barras). */
export interface DataContract {
  roles: readonly {
    key: string;
    label: I18nText;
    type: 'dimension' | 'measure' | 'time';
    required: boolean;
    multiple?: boolean;
  }[];
}

/** Campo do painel direito do editor. Declarativo: o editor monta o formulário (RFC-003, seção 3). */
export interface ConfigField {
  /** Caminho em `props` (ex.: "title", "axis.min"). */
  path: string;
  label: I18nText;
  /** `variable`: uma das variáveis globais do painel (controles, RFC-003 seção 4.1). */
  kind: 'text' | 'number' | 'boolean' | 'select' | 'color' | 'format' | 'field' | 'variable' | 'custom';
  options?: readonly { value: string; label: I18nText }[];
  /** Só com `kind: "custom"`: o editor procura este nome nos campos registrados pelo hospedeiro. */
  editor?: string;
}

/**
 * Editor de campo customizado (`kind: "custom"`), registrado pelo hospedeiro no provider pelo nome em
 * `editor` (RFC-003, seção 3). Recebe o valor atual e grava pelo `onChange`, que vira um comando do editor.
 */
export interface FieldEditorProps<V = unknown> {
  value: V;
  onChange: (value: V) => void;
  field: ConfigField;
  /** Tipo e props do widget, para editores que dependem de outros campos. */
  widget: { type: string; props: Readonly<Record<string, unknown>> };
}

export type FieldEditor = ComponentType<FieldEditorProps>;

export interface ConfigSchema {
  tabs: readonly { key: string; label: I18nText; fields: readonly ConfigField[] }[];
}

/** O que o blueprint pode mandar o widget fazer, e o que o widget emite (pacote add-blueprint). */
export interface ActionSpec {
  name: string;
  label: I18nText;
}
export interface EventSpec {
  name: string;
  label: I18nText;
}

export type WidgetStyle = Readonly<Record<string, unknown>>;

export interface WidgetDataField {
  field: string;
  type?: string | null;
  unit?: string | null;
}

/**
 * Campos de cada papel do `dataContract`, já resolvidos pelo invólucro a partir de `data.mapping` do
 * painel (RFC-003, seção 4.1). Papel com `multiple` pode ter vários campos; os demais, um.
 */
export type RoleMapping = Readonly<Record<string, readonly string[]>>;

/**
 * Estado do canal de um dataset de tempo real (ADR-011): `connected` ou `reconnecting` (a origem ou o canal
 * caiu; os dados mostrados são os últimos recebidos), e se a última entrega foi amostrada.
 */
export interface LiveState {
  state: 'connecting' | 'connected' | 'reconnecting';
  sampled: boolean;
}

/** Dados já resolvidos: o widget não busca dados (RFC-003, seção 3). */
export type WidgetData =
  | { status: 'loading'; fields?: undefined; rows?: undefined; error?: undefined; updatedAt?: string; mapping?: undefined; live?: LiveState }
  | { status: 'empty'; fields: readonly WidgetDataField[]; rows: readonly []; error?: undefined; updatedAt: string; mapping?: RoleMapping; live?: LiveState }
  | { status: 'ready'; fields: readonly WidgetDataField[]; rows: readonly Readonly<Record<string, unknown>>[]; error?: undefined; updatedAt: string; truncated?: boolean; mapping?: RoleMapping; live?: LiveState }
  | { status: 'error'; fields?: undefined; rows?: undefined; error: { code: string; message: string }; updatedAt?: string; mapping?: undefined; live?: undefined }
  /** Widget sem dataset (conteúdo, estrutura). */
  | { status: 'none'; fields?: undefined; rows?: undefined; error?: undefined; updatedAt?: undefined; mapping?: undefined; live?: undefined };

/**
 * Valores do tema Mantine do hospedeiro no esquema em vigor (RFC-003, seção 6; ADR-020). Cores em
 * hexadecimal ou CSS; tamanho de fonte em pixels.
 */
export interface ThemeTokens {
  fontFamily: string;
  /** Fonte pequena (rótulos de eixo, células). */
  fontSize: number;
  text: string;
  dimmed: string;
  border: string;
  /** Linhas de grade e divisórias suaves. */
  grid: string;
  /** Fundo da página. */
  body: string;
  /** Fundo de superfícies elevadas (dica, cabeçalho de tabela). */
  surface: string;
  hover: string;
  primary: string;
  /** Variação favorável e desfavorável (indicadores). */
  positive: string;
  negative: string;
}

/** Tokens das tabelas (desenhadas com Mantine sobre a TanStack Table, ADR-020). */
export interface TableTheme {
  fontFamily: string;
  fontSize: number;
  text: string;
  dimmed: string;
  border: string;
  headerBackground: string;
  stripe: string;
  hover: string;
}

/** Tema resolvido do painel: esquema, paleta, tema do ECharts e tokens de tabela. */
export interface ResolvedTheme {
  scheme: 'light' | 'dark';
  /** Cores categóricas da paleta do painel no esquema em vigor. */
  palette: readonly string[];
  /** Objeto de tema do ECharts, para `echarts.init(el, theme.chart)`. */
  chart: Readonly<Record<string, unknown>>;
  table: TableTheme;
  tokens: ThemeTokens;
}

export interface WidgetRenderProps<P = Record<string, unknown>> {
  props: P;
  style: WidgetStyle;
  data: WidgetData;
  size: { width: number; height: number };
  theme: ResolvedTheme;
  mode: 'edit' | 'view';
  emit: (event: string, payload?: unknown) => void;
}

export interface WidgetDefinition<P = Record<string, unknown>> {
  type: string;
  typeVersion: number;
  name: I18nText;
  category: WidgetCategory;
  icon: string;
  defaultSize: { grid: Size; canvas: Size };
  minSize: { grid: Size; canvas: Size };
  defaultProps: P;
  dataContract?: DataContract;
  acceptsStream?: boolean;
  /** Onde o widget tem implementação (ADR-014). */
  platforms: readonly ('web' | 'flutter')[];
  actions: readonly ActionSpec[];
  events: readonly EventSpec[];
  configSchema: ConfigSchema;
  /** Quando usar, para o assistente. */
  aiDescription: I18nText;
  migrate?: (props: unknown, from: number) => P;
  render: ComponentType<WidgetRenderProps<P>>;
}
