// Cliente da API do ArchBoard (tarefa 1.4). Um por provider; nada global. Toda resposta de erro vira
// ArchBoardProblem, com o `code` estável do servidor ou um código do cliente (CLIENT_ERROR).
import { ArchBoardProblem, CLIENT_ERROR } from './problema';
import { lerSse, type StreamEvent } from './sse';
import type {
  ConnectionInfo, DashboardDraft, DashboardSummary, DatasetDocument, DashboardVersionInfo, DataRequest, DataResponse, DatasetInfo, EditorSettings, Release, ReleaseSummary,
  ReleaseTarget, SettingInfo, TargetKind, TargetOption, DisplayLinkInfo, DisplayLinkRequest, CreatedDisplayLink, ConnectionRequest,
  ScheduleInfo, ScheduleRequest, ScheduleOptions, DeliveryInfo,
  AssistantDraftView, AssistantEvent, AssistantMessageBody, AssistantSessionView, AssistantWidgetType, AssetInfo,
  TemplateSummary, AppliedTemplate, SaveTemplateRequest, TemplateInfo, PackageReport, PackageChoice, PackageImportResult, MeInfo,
} from './tipos';

/** Token do hospedeiro: fixo ou obtido a cada chamada (renovação fica com o hospedeiro). */
export type TokenSource = string | null | undefined | (() => string | null | undefined | Promise<string | null | undefined>);

export interface ApiClientOptions {
  /** URL base da API, com o prefixo (ex.: "/api/archboard/v1" ou "https://bi.exemplo.com/api/archboard/v1"). */
  baseUrl: string;
  token?: TokenSource;
  /** Idioma das mensagens de erro do servidor (Accept-Language). */
  locale?: string;
  /** Implementação de fetch; padrão, a do navegador. */
  fetch?: typeof fetch;
  /**
   * Esquema do cabeçalho Authorization; `Display` só no cliente da exibição por link e `Render` só no da página de
   * desenho do envio agendado.
   */
  scheme?: 'Bearer' | 'Display' | 'Render';
}

export interface RequestOptions {
  signal?: AbortSignal;
}

export interface ApiClient {
  readonly baseUrl: string;
  getRelease(releaseId: string, options?: RequestOptions): Promise<Release>;
  getReleaseInSlot(slot: string, options?: RequestOptions): Promise<Release>;
  queryData(request: DataRequest, options?: RequestOptions): Promise<DataResponse>;
  /** Rascunho com a revisão, para a gravação otimista (ADR-023). */
  getDashboard(dashboardId: string, options?: RequestOptions): Promise<DashboardDraft>;
  /** Grava o rascunho só se a revisão ainda for a atual; senão, problema `dashboard.conflict` (409). */
  saveDashboard(dashboardId: string, document: unknown, revision: string | undefined, options?: RequestOptions): Promise<DashboardDraft>;
  /** Parâmetros efetivos que o visualizador usa, para quem vê painéis (ADR-023, adendo). */
  getViewerSettings(options?: RequestOptions): Promise<EditorSettings>;
  /** Parâmetros efetivos do tenant que o editor usa. */
  getEditorSettings(options?: RequestOptions): Promise<EditorSettings>;
  /** Catálogo de datasets visível para o usuário, com o contrato de saída. */
  listDatasets(options?: RequestOptions): Promise<DatasetInfo[]>;
  /** Versões nomeadas do rascunho, da mais recente à mais antiga. */
  listVersions(dashboardId: string, options?: RequestOptions): Promise<DashboardVersionInfo[]>;
  createVersion(dashboardId: string, label: string | undefined, options?: RequestOptions): Promise<DashboardVersionInfo>;
  /** Volta o rascunho ao documento da versão; devolve o rascunho com a nova revisão. */
  restoreVersion(dashboardId: string, number: number, options?: RequestOptions): Promise<DashboardDraft>;
  listReleases(dashboardId: string, options?: RequestOptions): Promise<ReleaseSummary[]>;
  /** Publica o rascunho gravado; painel inválido vem como problema com `violations` (422). */
  publish(dashboardId: string, targets: ReleaseTarget[], options?: RequestOptions): Promise<Release>;
  /** Volta o rascunho ao documento de uma publicação anterior. */
  revertRelease(dashboardId: string, releaseId: string, options?: RequestOptions): Promise<DashboardDraft>;
  getDataset(key: string, options?: RequestOptions): Promise<DatasetInfo>;
  /** Grava a definição; inválida vem como problema com `violations` (422). */
  saveDataset(key: string, document: DatasetDocument, options?: RequestOptions): Promise<DatasetInfo>;
  deleteDataset(key: string, options?: RequestOptions): Promise<void>;
  invalidateDatasetCache(key: string, options?: RequestOptions): Promise<void>;
  listConnections(options?: RequestOptions): Promise<ConnectionInfo[]>;
  /** Grava e confere a conexão: o núcleo conecta e recusa usuário com privilégio de escrita. */
  saveConnection(key: string, body: ConnectionRequest, options?: RequestOptions): Promise<ConnectionInfo>;
  deleteConnection(key: string, options?: RequestOptions): Promise<void>;
  /** Parâmetros do tenant com padrão, limite e origem (quem administra o tenant). */
  listSettings(options?: RequestOptions): Promise<SettingInfo[]>;
  /** Grava o valor do tenant, no formato JSON do tipo; fora da faixa vem como problema. */
  saveSetting(key: string, value: unknown, options?: RequestOptions): Promise<SettingInfo>;
  /** Painéis do tenant visíveis ao usuário, com modo e destinos. */
  listDashboards(options?: RequestOptions): Promise<DashboardSummary[]>;
  createDashboard(document: unknown, options?: RequestOptions): Promise<DashboardDraft>;
  duplicateDashboard(dashboardId: string, name: string, options?: RequestOptions): Promise<DashboardDraft>;
  deleteDashboard(dashboardId: string, options?: RequestOptions): Promise<void>;
  /** Papéis, usuários ou slots do `TargetDirectory`; sem diretório, lista vazia. */
  searchTargets(kind: TargetKind, query: string, options?: RequestOptions): Promise<TargetOption[]>;
  /** Links de exibição de uma publicação, sem o token (ADR-024). */
  listDisplayLinks(dashboardId: string, releaseId: string, options?: RequestOptions): Promise<DisplayLinkInfo[]>;
  /** Cria o link; o token só vem nesta resposta. */
  createDisplayLink(dashboardId: string, releaseId: string, body: DisplayLinkRequest, options?: RequestOptions): Promise<CreatedDisplayLink>;
  revokeDisplayLink(dashboardId: string, releaseId: string, linkId: string, options?: RequestOptions): Promise<void>;
  /** Envio agendado (ADR-031): grupos, canais, formatos e fuso; 403 para quem não pode agendar. */
  getScheduleOptions(options?: RequestOptions): Promise<ScheduleOptions>;
  listSchedules(dashboardId: string, options?: RequestOptions): Promise<ScheduleInfo[]>;
  createSchedule(dashboardId: string, body: ScheduleRequest, options?: RequestOptions): Promise<ScheduleInfo>;
  updateSchedule(id: string, body: ScheduleRequest, options?: RequestOptions): Promise<ScheduleInfo>;
  pauseSchedule(id: string, options?: RequestOptions): Promise<ScheduleInfo>;
  resumeSchedule(id: string, options?: RequestOptions): Promise<ScheduleInfo>;
  deleteSchedule(id: string, options?: RequestOptions): Promise<void>;
  listDeliveries(scheduleId: string, options?: RequestOptions): Promise<DeliveryInfo[]>;
  /**
   * Cliente da exibição por link (ADR-024): `getRelease` e `queryData` vão a `/display/release` e
   * `/display/data` com `Authorization: Display <token>`; o token nunca entra na URL. As demais chamadas
   * não existem para o link e são recusadas sem ir ao servidor.
   */
  forDisplay(token: string): ApiClient;
  /**
   * Cliente da página de desenho do envio agendado (ADR-031, item 6): as mesmas rotas `/display/*`, com
   * `Authorization: Render <tíquete>`. Imagens (`/display/assets`) não são servidas com o tíquete.
   */
  forRender(ticket: string): ApiClient;
  /** Prévia do dataset gravado, para quem gere datasets (RFC-002, seção 4.1). */
  previewDataset(key: string, params?: Record<string, unknown>, options?: RequestOptions): Promise<DataResponse>;
  /**
   * Abre o canal de tempo real (ADR-011) e chama `onEvent` a cada evento, até o servidor fechar ou o sinal abortar.
   * Recusa (sem permissão, limite) vem como ArchBoardProblem.
   */
  openStream(target: StreamTarget, onEvent: (e: StreamEvent) => void, options?: StreamOptions): Promise<void>;
  /** Cria a conversa do assistente para um painel, com o catálogo de widgets do designer (RFC-004, seção 2.3). */
  createAssistantSession(dashboardId: string, widgetTypes: AssistantWidgetType[], options?: RequestOptions): Promise<{ id: string; dashboardId: string }>;
  /** A conversa mais recente do usuário no painel; `null` se não houver. */
  getAssistantSession(dashboardId: string, options?: RequestOptions): Promise<AssistantSessionView | null>;
  /** Envia a mensagem; a resposta chega evento a evento até `done` ou `error`. */
  sendAssistantMessage(sessionId: string, body: AssistantMessageBody, onEvent: (e: AssistantEvent) => void, options?: RequestOptions): Promise<void>;
  /** Registra a decisão do autor sobre o rascunho. */
  decideAssistantDraft(sessionId: string, draftId: string, decision: 'accepted' | 'discarded', options?: RequestOptions): Promise<AssistantDraftView>;
  /** Arquivos do tenant (imagens e fontes), do mais recente ao mais antigo. */
  listAssets(options?: RequestOptions): Promise<AssetInfo[]>;
  /** Envia um arquivo; tipo não aceito (inclusive SVG) vem como `asset.type.not-allowed`, grande demais como `asset.too-large`. */
  uploadAsset(file: Blob, name: string, options?: RequestOptions): Promise<AssetInfo>;
  /** Conteúdo do arquivo; no cliente do telão por link, só os arquivos que a publicação mostra. */
  getAssetContent(id: string, options?: RequestOptions): Promise<Blob>;
  deleteAsset(id: string, options?: RequestOptions): Promise<void>;
  /** Galeria de templates: os do produto e os do tenant (RFC-004, seção 4). */
  listTemplates(options?: RequestOptions): Promise<TemplateSummary[]>;
  getTemplateThumbnail(id: string, options?: RequestOptions): Promise<Blob>;
  /** Cria um painel novo a partir do template; devolve o painel e o relatório de datasets. */
  applyTemplate(id: string, name?: string, options?: RequestOptions): Promise<AppliedTemplate>;
  /** Salva o rascunho gravado de um painel como template do tenant. */
  saveTemplate(body: SaveTemplateRequest, options?: RequestOptions): Promise<TemplateInfo>;
  /** Só quem administra o tenant; template do produto vem como `template.read-only`. */
  deleteTemplate(id: string, options?: RequestOptions): Promise<void>;
  /** Exporta os rascunhos dos painéis como pacote ZIP (só quem administra o tenant). */
  exportPackage(dashboardIds: string[], options?: RequestOptions): Promise<{ fileName: string; content: Blob }>;
  /** Analisa o pacote sem gravar nada. */
  analyzePackage(file: Blob, options?: RequestOptions): Promise<PackageReport>;
  /** Envia o pacote de novo, com a escolha de cada painel; grava tudo ou nada (ADR-028). */
  importPackage(file: Blob, choices: Record<string, PackageChoice>, options?: RequestOptions): Promise<PackageImportResult>;
  /** O escopo de quem chama: tenant, usuário, papéis e atributos, como o servidor os resolveu. */
  getMe(options?: RequestOptions): Promise<MeInfo>;
}

/** Canal de tempo real de um widget, ou a prévia de um dataset `stream`. */
export type StreamTarget =
  | { dataset: string; widgetId: string; releaseId: string; dashboardId?: undefined; preview?: false }
  | { dataset: string; widgetId: string; dashboardId: string; releaseId?: undefined; preview?: false }
  | { dataset: string; preview: true };

export interface StreamOptions extends RequestOptions {
  /** Último evento recebido, para a retomada. */
  lastEventId?: string;
}

const PROBLEM_JSON = 'application/problem+json';

/** Caminho do canal de tempo real (RFC-002, seções 4.1 e 8). */
function streamPath(t: StreamTarget): string {
  const d = encodeURIComponent(t.dataset);
  if (t.preview) return `/datasets/${d}/preview-stream`;
  const q = new URLSearchParams({ ...(t.releaseId ? { releaseId: t.releaseId } : { dashboardId: t.dashboardId! }), widgetId: t.widgetId });
  return `/streams/${d}?${q.toString()}`;
}

/** Abre um canal SSE com os cabeçalhos do cliente (idioma, Authorization) e o lê até o fim. */
async function abrirCanal(options: ApiClientOptions, baseUrl: string, path: string, onEvent: (e: StreamEvent) => void,
                          ro: StreamOptions = {}, body?: unknown): Promise<void> {
  const doFetch = options.fetch ?? ((input: RequestInfo | URL, init?: RequestInit) => fetch(input, init));
  const headers: Record<string, string> = { Accept: `text/event-stream, ${PROBLEM_JSON}` };
  if (options.locale) headers['Accept-Language'] = options.locale;
  const token = typeof options.token === 'function' ? await options.token() : options.token;
  if (token) headers.Authorization = `${options.scheme ?? 'Bearer'} ${token}`;
  if (ro.lastEventId) headers['Last-Event-ID'] = ro.lastEventId;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let resposta: Response;
  try {
    resposta = await doFetch(baseUrl + path, body === undefined ? { method: 'GET', headers, signal: ro.signal }
      : { method: 'POST', headers, body: JSON.stringify(body), signal: ro.signal });
  } catch (cause) {
    if (ro.signal?.aborted) return;
    throw new ArchBoardProblem({ status: 0, code: CLIENT_ERROR.NETWORK, cause });
  }
  try {
    await lerSse(resposta, onEvent, ro.signal);
  } catch (e) {
    if (ro.signal?.aborted) return;
    if (e instanceof ArchBoardProblem) throw e;
    throw new ArchBoardProblem({ status: 0, code: CLIENT_ERROR.NETWORK, cause: e });
  }
}

type Call = <T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body: unknown, ro?: RequestOptions,
                extra?: Record<string, string>, empty?: boolean) => Promise<T>;

/** Requisição à API com os cabeçalhos comuns; erro vira ArchBoardProblem. */
function makeCall(options: ApiClientOptions, baseUrl: string): Call {
  const doFetch = options.fetch ?? ((input: RequestInfo | URL, init?: RequestInit) => fetch(input, init));

  async function call<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body: unknown, ro: RequestOptions = {},
                         extra: Record<string, string> = {}, empty = method === 'DELETE'): Promise<T> {
    const headers: Record<string, string> = { Accept: `application/json, ${PROBLEM_JSON}`, ...extra };
    if (options.locale) headers['Accept-Language'] = options.locale;
    const token = typeof options.token === 'function' ? await options.token() : options.token;
    if (token) headers.Authorization = `${options.scheme ?? 'Bearer'} ${token}`;
    if (body !== undefined) headers['Content-Type'] = 'application/json';

    let response: Response;
    try {
      response = await doFetch(baseUrl + path, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: ro.signal,
      });
    } catch (cause) {
      // Abortar é decisão de quem chamou: segue como está, sem virar erro de rede.
      if (ro.signal?.aborted) throw cause;
      throw new ArchBoardProblem({ status: 0, code: CLIENT_ERROR.NETWORK, cause });
    }

    const text = await response.text();
    let parsed: unknown = undefined;
    if (text.length > 0) {
      try {
        parsed = JSON.parse(text);
      } catch (cause) {
        if (response.ok) {
          throw new ArchBoardProblem({ status: response.status, code: CLIENT_ERROR.INVALID_RESPONSE, cause });
        }
      }
    }
    if (!response.ok) {
      const isProblem = (response.headers.get('Content-Type') ?? '').includes(PROBLEM_JSON)
        || (parsed !== null && typeof parsed === 'object' && 'code' in (parsed as object));
      throw isProblem
        ? ArchBoardProblem.fromBody(response.status, parsed)
        : new ArchBoardProblem({ status: response.status, code: CLIENT_ERROR.HTTP, extensions: { status: response.status } });
    }
    // Excluir e invalidar respondem sem corpo (204).
    if (empty && parsed === undefined) return undefined as T;
    if (parsed === undefined || parsed === null || typeof parsed !== 'object') {
      throw new ArchBoardProblem({ status: response.status, code: CLIENT_ERROR.INVALID_RESPONSE });
    }
    return parsed as T;
  }
  return call;
}

type Raw = (method: 'GET' | 'POST', path: string, body: Blob | string | undefined, ro?: RequestOptions) => Promise<Response>;

/** Requisição com corpo ou resposta binária (arquivos); erro vira ArchBoardProblem, como em `makeCall`. */
function makeRaw(options: ApiClientOptions, baseUrl: string): Raw {
  const doFetch = options.fetch ?? ((input: RequestInfo | URL, init?: RequestInit) => fetch(input, init));
  return async (method, path, body, ro = {}) => {
    const headers: Record<string, string> = { Accept: `*/*, ${PROBLEM_JSON}` };
    if (options.locale) headers['Accept-Language'] = options.locale;
    const token = typeof options.token === 'function' ? await options.token() : options.token;
    if (token) headers.Authorization = `${options.scheme ?? 'Bearer'} ${token}`;
    if (body !== undefined) headers['Content-Type'] = typeof body === 'string' ? 'application/json' : 'application/octet-stream';
    let response: Response;
    try {
      response = await doFetch(baseUrl + path, { method, headers, body, signal: ro.signal });
    } catch (cause) {
      if (ro.signal?.aborted) throw cause;
      throw new ArchBoardProblem({ status: 0, code: CLIENT_ERROR.NETWORK, cause });
    }
    if (!response.ok) {
      const text = await response.text();
      let parsed: unknown;
      try { parsed = text ? JSON.parse(text) : undefined; } catch { parsed = undefined; }
      throw parsed !== null && typeof parsed === 'object' && 'code' in (parsed as object)
        ? ArchBoardProblem.fromBody(response.status, parsed)
        : new ArchBoardProblem({ status: response.status, code: CLIENT_ERROR.HTTP, extensions: { status: response.status } });
    }
    return response;
  };
}

export function createApiClient(options: ApiClientOptions): ApiClient {
  const baseUrl = options.baseUrl.replace(/\/+$/, '');
  const call = makeCall(options, baseUrl);
  const raw = makeRaw(options, baseUrl);
  return {
    baseUrl,
    getRelease: (id, ro) => call<Release>('GET', `/releases/${encodeURIComponent(id)}`, undefined, ro),
    getReleaseInSlot: (slot, ro) => call<Release>('GET', `/releases?slot=${encodeURIComponent(slot)}`, undefined, ro),
    queryData: (request, ro) => call<DataResponse>('POST', '/data', request, ro),
    getDashboard: (id, ro) => call<DashboardDraft>('GET', `/dashboards/${encodeURIComponent(id)}`, undefined, ro),
    saveDashboard: (id, document, revision, ro) => call<DashboardDraft>('PUT', `/dashboards/${encodeURIComponent(id)}`, document, ro,
      revision ? { 'If-Match': `"${revision}"` } : {}),
    getViewerSettings: (ro) => call<EditorSettings>('GET', '/settings/viewer', undefined, ro),
    getEditorSettings: (ro) => call<EditorSettings>('GET', '/settings/effective', undefined, ro),
    listDatasets: (ro) => call<DatasetInfo[]>('GET', '/datasets', undefined, ro),
    listVersions: (id, ro) => call<DashboardVersionInfo[]>('GET', `/dashboards/${encodeURIComponent(id)}/versions`, undefined, ro),
    createVersion: (id, label, ro) => call<DashboardVersionInfo>('POST', `/dashboards/${encodeURIComponent(id)}/versions`, label ? { label } : {}, ro),
    restoreVersion: (id, n, ro) => call<DashboardDraft>('POST', `/dashboards/${encodeURIComponent(id)}/versions/${n}/restore`, undefined, ro),
    listReleases: (id, ro) => call<ReleaseSummary[]>('GET', `/dashboards/${encodeURIComponent(id)}/releases`, undefined, ro),
    publish: (id, targets, ro) => call<Release>('POST', `/dashboards/${encodeURIComponent(id)}/releases`, { targets }, ro),
    revertRelease: (id, releaseId, ro) =>
      call<DashboardDraft>('POST', `/dashboards/${encodeURIComponent(id)}/releases/${encodeURIComponent(releaseId)}/revert`, undefined, ro),
    getDataset: (key, ro) => call<DatasetInfo>('GET', `/datasets/${encodeURIComponent(key)}`, undefined, ro),
    saveDataset: (key, doc, ro) => call<DatasetInfo>('PUT', `/datasets/${encodeURIComponent(key)}`, doc, ro),
    deleteDataset: async (key, ro) => { await call<unknown>('DELETE', `/datasets/${encodeURIComponent(key)}`, undefined, ro); },
    invalidateDatasetCache: async (key, ro) => {
      await call<unknown>('POST', `/datasets/${encodeURIComponent(key)}/cache/invalidate`, undefined, ro, {}, true);
    },
    listConnections: (ro) => call<ConnectionInfo[]>('GET', '/connections', undefined, ro),
    saveConnection: (key, body, ro) => call<ConnectionInfo>('PUT', `/connections/${encodeURIComponent(key)}`, { key, ...body }, ro),
    deleteConnection: async (key, ro) => { await call<unknown>('DELETE', `/connections/${encodeURIComponent(key)}`, undefined, ro); },
    listSettings: (ro) => call<SettingInfo[]>('GET', '/settings', undefined, ro),
    saveSetting: (key, value, ro) => call<SettingInfo>('PUT', `/settings/${encodeURIComponent(key)}`, { value }, ro),
    listDashboards: (ro) => call<DashboardSummary[]>('GET', '/dashboards', undefined, ro),
    createDashboard: (doc, ro) => call<DashboardDraft>('POST', '/dashboards', doc, ro),
    duplicateDashboard: (id, name, ro) => call<DashboardDraft>('POST', `/dashboards/${encodeURIComponent(id)}/duplicate`, { name }, ro),
    deleteDashboard: async (id, ro) => { await call<unknown>('DELETE', `/dashboards/${encodeURIComponent(id)}`, undefined, ro); },
    searchTargets: (kind, q, ro) =>
      call<TargetOption[]>('GET', `/release-targets?${new URLSearchParams({ kind, q }).toString()}`, undefined, ro),
    listDisplayLinks: (id, rid, ro) => call<DisplayLinkInfo[]>('GET', displayLinksPath(id, rid), undefined, ro),
    createDisplayLink: (id, rid, body, ro) => call<CreatedDisplayLink>('POST', displayLinksPath(id, rid), body, ro),
    revokeDisplayLink: async (id, rid, linkId, ro) => {
      await call<unknown>('DELETE', `${displayLinksPath(id, rid)}/${encodeURIComponent(linkId)}`, undefined, ro);
    },
    getScheduleOptions: (ro) => call<ScheduleOptions>('GET', '/schedules/options', undefined, ro),
    listSchedules: (id, ro) => call<ScheduleInfo[]>('GET', `/schedules?${new URLSearchParams({ dashboardId: id }).toString()}`, undefined, ro),
    createSchedule: (id, body, ro) => call<ScheduleInfo>('POST', '/schedules', { dashboardId: id, ...body }, ro),
    updateSchedule: (id, body, ro) => call<ScheduleInfo>('PUT', `/schedules/${encodeURIComponent(id)}`, body, ro),
    pauseSchedule: (id, ro) => call<ScheduleInfo>('POST', `/schedules/${encodeURIComponent(id)}/pause`, undefined, ro),
    resumeSchedule: (id, ro) => call<ScheduleInfo>('POST', `/schedules/${encodeURIComponent(id)}/resume`, undefined, ro),
    deleteSchedule: async (id, ro) => { await call<unknown>('DELETE', `/schedules/${encodeURIComponent(id)}`, undefined, ro); },
    listDeliveries: (id, ro) => call<DeliveryInfo[]>('GET', `/schedules/${encodeURIComponent(id)}/deliveries`, undefined, ro),
    forDisplay: (token) => createDisplayClient(options, token),
    forRender: (ticket) => createDisplayClient(options, ticket, 'Render'),
    previewDataset: (key, params, ro) => call<DataResponse>('POST', `/datasets/${encodeURIComponent(key)}/preview`, { params: params ?? {} }, ro),
    openStream: (target, onEvent, ro) => abrirCanal(options, baseUrl, streamPath(target), onEvent, ro),
    createAssistantSession: (dashboardId, widgetTypes, ro) =>
      call<{ id: string; dashboardId: string }>('POST', '/assistant/sessions', { dashboardId, widgetTypes }, ro),
    getAssistantSession: async (dashboardId, ro) =>
      (await call<AssistantSessionView | undefined>('GET', `/assistant/sessions?dashboardId=${encodeURIComponent(dashboardId)}`,
        undefined, ro, {}, true)) ?? null,
    sendAssistantMessage: (sessionId, body, onEvent, ro) =>
      abrirCanal(options, baseUrl, `/assistant/sessions/${encodeURIComponent(sessionId)}/messages`,
        (e) => onEvent({ type: e.event, ...(e.data as object) } as AssistantEvent), ro, body),
    decideAssistantDraft: (sessionId, draftId, decision, ro) =>
      call<AssistantDraftView>('POST', `/assistant/sessions/${encodeURIComponent(sessionId)}/drafts/${encodeURIComponent(draftId)}/decision`,
        { decision }, ro),
    listAssets: (ro) => call<AssetInfo[]>('GET', '/assets', undefined, ro),
    uploadAsset: async (file, name, ro) => {
      const r = await raw('POST', `/assets?${new URLSearchParams({ name }).toString()}`, file, ro);
      return (await r.json()) as AssetInfo;
    },
    getAssetContent: async (id, ro) => (await raw('GET', `/assets/${encodeURIComponent(id)}`, undefined, ro)).blob(),
    deleteAsset: async (id, ro) => { await call<unknown>('DELETE', `/assets/${encodeURIComponent(id)}`, undefined, ro); },
    listTemplates: (ro) => call<TemplateSummary[]>('GET', '/templates', undefined, ro),
    getTemplateThumbnail: async (id, ro) => (await raw('GET', `/templates/${encodeURIComponent(id)}/thumbnail`, undefined, ro)).blob(),
    applyTemplate: (id, name, ro) => call<AppliedTemplate>('POST', `/templates/${encodeURIComponent(id)}/apply`, name ? { name } : {}, ro),
    saveTemplate: (body, ro) => call<TemplateInfo>('POST', '/templates', body, ro),
    deleteTemplate: async (id, ro) => { await call<unknown>('DELETE', `/templates/${encodeURIComponent(id)}`, undefined, ro); },
    exportPackage: async (dashboardIds, ro) => {
      const r = await raw('POST', '/packages/export', JSON.stringify({ dashboardIds }), ro);
      const nome = /filename="?([^";]+)"?/.exec(r.headers.get('Content-Disposition') ?? '')?.[1] ?? 'archboard-paineis.zip';
      return { fileName: nome, content: await r.blob() };
    },
    analyzePackage: async (file, ro) => (await (await raw('POST', '/packages/analyze', file, ro)).json()) as PackageReport,
    importPackage: async (file, choices, ro) => {
      const q = new URLSearchParams();
      for (const [id, c] of Object.entries(choices)) q.append('choice', `${id}:${c}`);
      const s = q.toString();
      return (await (await raw('POST', `/packages/import${s ? `?${s}` : ''}`, file, ro)).json()) as PackageImportResult;
    },
    getMe: (ro) => call<MeInfo>('GET', '/me', undefined, ro),
  };
}

function displayLinksPath(dashboardId: string, releaseId: string): string {
  return `/dashboards/${encodeURIComponent(dashboardId)}/releases/${encodeURIComponent(releaseId)}/display-links`;
}

/** Cliente da exibição por link: só a publicação e os dados do link, com `Authorization: Display`. */
function createDisplayClient(options: ApiClientOptions, token: string, scheme: 'Display' | 'Render' = 'Display'): ApiClient {
  const base = createApiClient({ ...options, token, scheme });
  const recusar = () => Promise.reject(new ArchBoardProblem({ status: 0, code: CLIENT_ERROR.DISPLAY_UNSUPPORTED }));
  const client = Object.fromEntries(Object.entries(base).map(([k, v]) => [k, typeof v === 'function' ? recusar : v])) as unknown as ApiClient;
  const call = makeCall({ ...options, token, scheme }, base.baseUrl);
  // A publicação é sempre a do link: id e slot pedidos não vão ao servidor.
  const release = (ro?: RequestOptions) => call<Release>('GET', '/display/release', undefined, ro);
  return {
    ...client,
    getRelease: (_id, ro) => release(ro),
    getReleaseInSlot: (_slot, ro) => release(ro),
    queryData: (request, ro) => call<DataResponse>('POST', '/display/data', request, ro),
    // Parâmetros do visualizador do tenant do link (ADR-024, adendo de 03/12/2026).
    getViewerSettings: (ro) => call<EditorSettings>('GET', '/display/settings', undefined, ro),
    // Tempo real no telão pelo link (ADR-024, adendo): a publicação é a do link.
    openStream: (target, onEvent, ro) => (target.preview ? recusar()
      : abrirCanal({ ...options, token, scheme }, base.baseUrl,
        `/display/streams/${encodeURIComponent(target.dataset)}?${new URLSearchParams({ widgetId: target.widgetId }).toString()}`, onEvent, ro)),
    // Imagens do telão: só as que a publicação do link mostra (RFC-003, seção 4.1).
    getAssetContent: scheme === 'Render' ? recusar : async (id, ro) =>
      (await makeRaw({ ...options, token, scheme }, base.baseUrl)('GET', `/display/assets/${encodeURIComponent(id)}`, undefined, ro)).blob(),
    forDisplay: (t) => createDisplayClient(options, t),
    forRender: (t) => createDisplayClient(options, t, 'Render'),
  };
}


/** Mensagem para a pessoa: a do servidor, já no idioma; a do cliente, dos pacotes de idioma. */
export function problemMessage(e: unknown, t: (key: string, params?: Record<string, string | number>) => string): string {
  if (e instanceof ArchBoardProblem) {
    if (e.detail) return e.detail;
    switch (e.code) {
      case CLIENT_ERROR.NETWORK: return t('erro.rede');
      case CLIENT_ERROR.HTTP: return t('erro.http', { status: e.status });
      case CLIENT_ERROR.INVALID_RESPONSE: return t('erro.resposta-invalida');
      case CLIENT_ERROR.DISPLAY_UNSUPPORTED: return t('erro.exibicao-nao-suportada');
      // Sem detalhe nem título, o status ainda diz mais que "erro inesperado".
      default: return e.title ?? (e.status > 0 ? t('erro.http', { status: e.status }) : t('erro.desconhecido'));
    }
  }
  return t('erro.desconhecido');
}
