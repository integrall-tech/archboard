// Formas da API do ArchBoard que o visualizador consome (RFC-002, seção 4; Views.java do archboard-rest).
import type { Dashboard } from '../modelo';

export interface ReleaseTarget {
  slot?: string | null;
  role?: string | null;
  userId?: string | null;
}

/** Publicação: documento imutável que o visualizador exibe. */
export interface Release {
  id: string;
  dashboardId: string;
  number: number;
  datasets: string[];
  targets: ReleaseTarget[];
  publishedAt: string;
  publishedBy: string;
  document: Dashboard;
}

/**
 * Pedido de dados. Só chaves e parâmetros: nunca SQL, URL ou credencial, e nunca tenant, usuário ou
 * escopo, que o servidor define (ADR-007).
 */
export interface DataRequest {
  releaseId?: string;
  dashboardId?: string;
  widgetId: string;
  dataset: string;
  params?: Readonly<Record<string, unknown>>;
}

export interface DataField {
  field: string;
  type?: string | null;
  unit?: string | null;
}

export interface DataResponse {
  fields: DataField[];
  rows: Record<string, unknown>[];
  meta: { cached: boolean; truncated: boolean; generatedAt: string };
}

/** Rascunho do painel, para o editor (RFC-004, seção 3). `revision` é a do cabeçalho `ETag` (ADR-023). */
export interface DashboardDraft {
  id: string;
  name: string;
  createdAt: string;
  createdBy: string;
  updatedAt: string;
  updatedBy: string;
  activeReleaseId: string | null;
  revision: string;
  document: Dashboard;
}

/** Valores efetivos dos parâmetros que o editor usa (`GET /settings/effective`, ADR-023). */
export type EditorSettings = Readonly<Record<string, unknown>>;

/** Dataset do catálogo, como `GET /datasets` devolve (contrato de saída para o editor). */
export interface DatasetInfo {
  key: string;
  name: string;
  type: string;
  /** `TENANT` ou `PLATFORM`: dataset da plataforma não se edita no tenant. */
  origin?: string;
  /** Regra de tenant (`required`, `none`, `global`) e escopo por usuário. */
  tenantRule?: string;
  byAttribute?: boolean;
  attribute?: string | null;
  /** Definição completa (com o SQL): só para quem gere datasets; para os demais, `null`. */
  document?: DatasetDocument | null;
  /** `options`: valores aceitos, declarados pela fonte, só em `string` e `stringList` (spec data-access, "Opções de parâmetro"). */
  params: { name: string; type: string; required: boolean; options?: DatasetParamOption[] }[];
  output: { field: string; type?: string | null; role?: string | null; unit?: string | null; format?: string | null }[];
}

/** Valor aceito por um parâmetro de dataset, com o rótulo do designer. */
export interface DatasetParamOption {
  value: string;
  label?: string | null;
}

/** Versão nomeada do rascunho (lista sem o documento). */
export interface DashboardVersionInfo {
  id: string;
  number: number;
  label: string | null;
  createdAt: string;
  createdBy: string;
}

/** Tipo de destino da publicação (ADR-023). */
export type TargetKind = 'role' | 'user' | 'slot';

/** Opção do `TargetDirectory` do hospedeiro. */
export interface TargetOption {
  value: string;
  label: string;
}

/** Publicação na lista do painel: sem o documento. */
export type ReleaseSummary = Omit<Release, 'document'> & { document?: Release['document'] | null };

/** Linha da lista de painéis (`GET /dashboards`, ADR-023): modo de layout e destinos da publicação ativa. */
export interface DashboardSummary {
  id: string;
  name: string;
  updatedAt: string;
  updatedBy: string;
  activeReleaseId: string | null;
  /** Número da publicação ativa; nulo se nunca publicado (servidor antigo: ausente). */
  activeReleaseNumber?: number | null;
  layoutMode: string | null;
  targets: ReleaseTarget[];
}

/** Definição de dataset (RFC-002, seção 2). */
export interface DatasetDocument {
  key: string;
  name: string;
  type: string;
  connection?: string;
  scope: { tenant: string; user?: string; attribute?: string; bypassRoles?: string[] };
  params?: { name: string; type: string; required?: boolean }[];
  definition: Record<string, unknown>;
  output?: { field: string; type?: string; role?: string; unit?: string; format?: string }[];
  cache?: { ttlSeconds?: number };
  limits?: { maxRows?: number; timeoutSeconds?: number };
  [k: string]: unknown;
}

/** Conexão SQL do tenant. A senha entra e nunca sai: `hasSecret` diz se há uma gravada. */
/** Tipo de conexão (ADR-025). */
/** `llm`: chave do provedor de modelo do assistente (ADR-026, adendo); não serve a dataset. */
export type ConnectionKind = 'jdbc' | 'http' | 'websocket' | 'mqtt' | 'llm';

/** Conexão como a API devolve: o segredo nunca vem, só se está definido. */
export interface ConnectionInfo {
  key: string;
  kind: ConnectionKind;
  /** URL JDBC, URL base HTTP, URL WebSocket ou endereço do broker; sem credencial. */
  url: string;
  username: string | null;
  /** Nome do cabeçalho secreto em HTTP e WebSocket (ex.: `Authorization`). */
  secretName: string | null;
  hasSecret: boolean;
  dialect: string | null;
  updatedAt: string;
  updatedBy: string;
}

/** Tipo de um parâmetro do catálogo (RFC-005). */
export type SettingType = 'TEXT' | 'INTEGER' | 'BOOLEAN' | 'DURATION' | 'SIZE' | 'ENUM' | 'LIST' | 'INTEGER_MAP';

/**
 * Parâmetro do tenant como o núcleo descreve (`GET /settings`). Valores de lista, mapa e booleano chegam
 * como texto JSON; `limit` é o teto ou piso da instalação (`limitKind`).
 */
export interface SettingInfo {
  key: string;
  group: string;
  type: SettingType;
  defaultValue: unknown;
  minimum: unknown;
  allowed: string[];
  limit: unknown;
  limitKey: string | null;
  limitKind: 'CEILING' | 'FLOOR' | null;
  value: unknown;
  origin: 'CATALOG' | 'INSTALLATION' | 'TENANT';
}

/** Link de exibição de telão (ADR-024), como a lista devolve: nunca o token nem o hash. */
export interface DisplayLinkInfo {
  id: string;
  dashboardId: string;
  releaseId: string;
  name: string;
  /** Atributos de escopo fixos do link (por exemplo `vendedorId`). */
  attributes: Record<string, unknown>;
  expiresAt: string;
  createdAt: string;
  createdBy: string;
  revokedAt?: string | null;
  revokedBy?: string | null;
  lastUsedAt?: string | null;
  status: 'ACTIVE' | 'REVOKED' | 'EXPIRED';
}

/** Pedido de criação de link de exibição. */
export interface DisplayLinkRequest {
  name: string;
  validityDays: number;
  attributes?: Record<string, unknown>;
}

/** Link recém-criado: o único momento em que o token aparece. */
export interface CreatedDisplayLink extends DisplayLinkInfo {
  token: string;
}

/** Gravação de conexão (ADR-025). Sem `secret`, o segredo gravado fica. */
export interface ConnectionRequest {
  kind: ConnectionKind;
  url: string;
  username?: string;
  secretName?: string;
  /** Senha ou valor do cabeçalho secreto: só entra, nunca sai. */
  secret?: string;
}

// ------------------------------------------------------------------ assistente (add-design-assistant; RFC-004, seção 2)

/** Operação de patch proposta pelo assistente (RFC-004, seção 2.2). */
export type AssistantPatchOp =
  | { op: 'addWidget'; widget: Record<string, unknown> }
  | { op: 'updateWidget'; id: string; set: Record<string, unknown> }
  | { op: 'moveWidget'; id: string; placement: Record<string, unknown> }
  | { op: 'removeWidget'; id: string }
  | { op: 'addVariable'; variable: Record<string, unknown> }
  | { op: 'addFilter'; filter: Record<string, unknown> }
  | { op: 'setTheme'; theme: Record<string, unknown> }
  | { op: 'setLayout'; layout: Record<string, unknown> };

export interface AssistantPatch {
  summary: string;
  ops: AssistantPatchOp[];
}

/** Tipo de widget como o assistente o vê: o frontend manda o catálogo ao criar a sessão. */
export interface AssistantWidgetType {
  type: string;
  typeVersion: number;
  category: string;
  /** No idioma do usuário. */
  aiDescription: string;
  dataContract?: Record<string, unknown>;
  configSchema?: Record<string, unknown>;
  defaultSize?: Record<string, unknown>;
}

/** Eventos SSE da resposta do assistente (RFC-004, seção 2.3). */
export type AssistantEvent =
  | { type: 'text'; delta: string }
  | { type: 'tool'; name: string; status: 'started' | 'finished' | 'failed' }
  | { type: 'draft'; draftId: string; summary: string; patch: AssistantPatch }
  | { type: 'question'; text: string }
  | { type: 'done'; tokens: number; toolCalls: number }
  | { type: 'error'; code: string };

export interface AssistantDraftView {
  draftId: string;
  summary: string | null;
  patch: AssistantPatch;
  decision: 'accepted' | 'discarded' | null;
  createdAt: string;
  decidedAt: string | null;
}

export interface AssistantSessionView {
  id: string;
  dashboardId: string;
  messages: { role: 'user' | 'assistant'; text: string; createdAt: string }[];
  drafts: AssistantDraftView[];
}

export interface AssistantMessageBody {
  text: string;
  /** Widgets selecionados no designer. */
  selection?: string[];
  /** Rascunho em discussão ("ajustar"). */
  draftId?: string;
}

/** Arquivo do repositório do tenant (RFC-003, seção 4), sem o conteúdo. */
export interface AssetInfo {
  id: string;
  /** Nome original, só para mostrar. */
  name: string;
  /** Tipo conferido pelo conteúdo no servidor: image/png, image/jpeg, image/webp, font/woff2, font/woff, font/ttf. */
  mediaType: string;
  size: number;
  sha256: string;
  createdAt: string;
  createdBy?: string | null;
}

/** Template na galeria (RFC-004, seção 4), com os datasets que faltam no tenant de quem vê. */
export interface TemplateSummary {
  id: string;
  /** `product` (do hospedeiro, só leitura) ou `tenant`. */
  source: 'product' | 'tenant';
  name: string;
  category?: string | null;
  mode: string;
  widgetCount: number;
  datasets: string[];
  missingDatasets: string[];
  /** Se há miniatura em `getTemplateThumbnail`. */
  thumbnail: boolean;
}

/** Painel criado a partir de um template, com o relatório de datasets. */
export interface AppliedTemplate {
  dashboard: DashboardDraft;
  presentDatasets: string[];
  missingDatasets: string[];
}

export interface SaveTemplateRequest {
  /** O rascunho gravado do painel vira o template. */
  dashboardId: string;
  name: string;
  category?: string;
  /** PNG, JPEG ou WebP em base64, sem o prefixo `data:`. */
  thumbnail?: string;
}

export interface TemplateInfo {
  id: string;
  source: 'product' | 'tenant';
  name: string;
  category?: string | null;
  createdAt?: string | null;
  createdBy?: string | null;
}

/** Relatório da análise de um pacote (RFC-004, seção 5), antes de gravar. */
export interface PackageReport {
  formatVersion: number;
  editorVersion: string;
  exportedAt?: string | null;
  /** `new` ou `conflict` (já existe no tenant com esse id). */
  dashboards: { id: string; name: string; schemaVersion: number; status: 'new' | 'conflict'; existingName?: string | null }[];
  /** `create`, `exists` (não é sobrescrito) ou `not-allowed` (quem importa não cria datasets). */
  datasets: { key: string; status: 'create' | 'exists' | 'not-allowed'; connection?: string | null; connectionMissing: boolean }[];
  /** Usados pelos painéis, sem existir no tenant nem vir no pacote. */
  missingDatasets: string[];
  /** `new`, `same` (mesmo conteúdo já no tenant) ou `renamed` (ganha id novo). */
  assets: { id: string; mediaType: string; size: number; status: 'new' | 'same' | 'renamed' }[];
  migrations: number;
}

export type PackageChoice = 'copy' | 'replace' | 'skip';

export interface PackageImportResult {
  created: string[];
  replaced: string[];
  /** Id do pacote para o id da cópia. */
  copies: Record<string, string>;
  skipped: string[];
  datasetsCreated: string[];
  assetsCreated: string[];
  renamedAssets: Record<string, string>;
}

/** O escopo de quem chama, como o servidor o resolveu (`GET /me`). */
export interface MeInfo {
  tenantId: string;
  userId: string;
  /** Papéis do ArchBoard que o usuário tem. */
  roles: string[];
  /** Papéis do token que o ArchBoard não usa. */
  unrecognizedRoles: string[];
  attributes: Record<string, unknown>;
  /** Todos os papéis que o ArchBoard reconhece. */
  recognizedRoles: string[];
}

/** Agenda de envio de um painel (ADR-031; `/schedules`). Hora no fuso do tenant. */
export interface ScheduleInfo {
  id: string;
  dashboardId: string;
  frequency: 'daily' | 'weekly' | 'monthly';
  /** Na semanal: `monday` a `sunday`. */
  dayOfWeek: string | null;
  /** Na mensal: 1 a 28, ou 0 para o último dia. */
  dayOfMonth: number | null;
  /** `HH:mm`. */
  time: string;
  format: 'png' | 'pdf';
  groups: string[];
  channel: string;
  active: boolean;
  nextRunAt: string | null;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
}

/** Corpo de criação ou alteração de uma agenda. */
export interface ScheduleRequest {
  frequency: ScheduleInfo['frequency'];
  dayOfWeek?: string | null;
  dayOfMonth?: number | null;
  time: string;
  format: ScheduleInfo['format'];
  groups: string[];
  channel: string;
}

/** O que o formulário da agenda oferece no tenant (`/schedules/options`). */
export interface ScheduleOptions {
  groups: { id: string; name: string }[];
  channels: { key: string; name: string }[];
  formats: string[];
  timezone: string;
}

/** Linha do histórico de envios: sem arquivo, escopo, endereços nem usuários. */
export interface DeliveryInfo {
  id: string;
  occurrence: string;
  startedAt: string;
  finishedAt: string;
  releaseId: string | null;
  releaseNumber: number | null;
  groupId: string | null;
  recipients: number;
  attempt: number;
  status: 'sent' | 'partial' | 'failed' | 'skipped';
  errorCode: string | null;
  retryAt: string | null;
}
