// Cliente da API do ArchBoard (tarefa 1.4). Um por provider; nada global. Toda resposta de erro vira
// ArchBoardProblem, com o `code` estável do servidor ou um código do cliente (CLIENT_ERROR).
import { ArchBoardProblem, CLIENT_ERROR } from './problema';
import type { DashboardDraft, DataRequest, DataResponse, DatasetInfo, EditorSettings, Release } from './tipos';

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
  /** Parâmetros efetivos do tenant que o editor usa. */
  getEditorSettings(options?: RequestOptions): Promise<EditorSettings>;
  /** Catálogo de datasets visível para o usuário, com o contrato de saída. */
  listDatasets(options?: RequestOptions): Promise<DatasetInfo[]>;
}

const PROBLEM_JSON = 'application/problem+json';

export function createApiClient(options: ApiClientOptions): ApiClient {
  const baseUrl = options.baseUrl.replace(/\/+$/, '');
  const doFetch = options.fetch ?? ((input: RequestInfo | URL, init?: RequestInit) => fetch(input, init));

  async function call<T>(method: 'GET' | 'POST' | 'PUT', path: string, body: unknown, ro: RequestOptions = {},
                         extra: Record<string, string> = {}): Promise<T> {
    const headers: Record<string, string> = { Accept: `application/json, ${PROBLEM_JSON}`, ...extra };
    if (options.locale) headers['Accept-Language'] = options.locale;
    const token = typeof options.token === 'function' ? await options.token() : options.token;
    if (token) headers.Authorization = `Bearer ${token}`;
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
    if (parsed === undefined || parsed === null || typeof parsed !== 'object') {
      throw new ArchBoardProblem({ status: response.status, code: CLIENT_ERROR.INVALID_RESPONSE });
    }
    return parsed as T;
  }

  return {
    baseUrl,
    getRelease: (id, ro) => call<Release>('GET', `/releases/${encodeURIComponent(id)}`, undefined, ro),
    getReleaseInSlot: (slot, ro) => call<Release>('GET', `/releases?slot=${encodeURIComponent(slot)}`, undefined, ro),
    queryData: (request, ro) => call<DataResponse>('POST', '/data', request, ro),
    getDashboard: (id, ro) => call<DashboardDraft>('GET', `/dashboards/${encodeURIComponent(id)}`, undefined, ro),
    saveDashboard: (id, document, revision, ro) => call<DashboardDraft>('PUT', `/dashboards/${encodeURIComponent(id)}`, document, ro,
      revision ? { 'If-Match': `"${revision}"` } : {}),
    getEditorSettings: (ro) => call<EditorSettings>('GET', '/settings/effective', undefined, ro),
    listDatasets: (ro) => call<DatasetInfo[]>('GET', '/datasets', undefined, ro),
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
      default: return e.title ?? t('erro.desconhecido');
    }
  }
  return t('erro.desconhecido');
}
