// Erro da API em problem+json (RFC 9457), como o servidor responde (tarefa 1.4). O `code` é estável e
// é o que o código consulta; `detail` já vem no idioma pedido em Accept-Language; os valores do erro
// chegam como extensões.

/** Códigos dos erros que nascem no cliente, sem resposta problem+json do servidor. */
export const CLIENT_ERROR = {
  /** A requisição não chegou ao servidor (rede, CORS, abortada pelo navegador). */
  NETWORK: 'client.network',
  /** Resposta de erro que não é problem+json. Extensão: `status`. */
  HTTP: 'client.http',
  /** Resposta de sucesso com corpo que não é JSON. */
  INVALID_RESPONSE: 'client.invalid-response',
  /** Chamada que o cliente da exibição por link não faz (ADR-024). */
  DISPLAY_UNSUPPORTED: 'client.display-unsupported',
} as const;

const STANDARD = new Set(['type', 'title', 'status', 'detail', 'instance', 'code']);

export class ArchBoardProblem extends Error {
  override readonly name = 'ArchBoardProblem';
  readonly status: number;
  readonly code: string;
  readonly title: string | undefined;
  readonly detail: string | undefined;
  readonly type: string | undefined;
  readonly instance: string | undefined;
  /** Membros fora do padrão: os valores do erro (ex.: `name`, `dataset`, `violations`). */
  readonly extensions: Readonly<Record<string, unknown>>;

  constructor(init: {
    status: number;
    code: string;
    title?: string;
    detail?: string;
    type?: string;
    instance?: string;
    extensions?: Record<string, unknown>;
    cause?: unknown;
  }) {
    super(init.detail ?? init.title ?? init.code, { cause: init.cause });
    this.status = init.status;
    this.code = init.code;
    this.title = init.title;
    this.detail = init.detail;
    this.type = init.type;
    this.instance = init.instance;
    this.extensions = Object.freeze({ ...(init.extensions ?? {}) });
  }

  /** Erro nascido no cliente: não há `detail` do servidor, e a mensagem sai dos pacotes de idioma. */
  get fromClient(): boolean {
    return this.code.startsWith('client.');
  }

  static fromBody(status: number, body: unknown): ArchBoardProblem {
    const o = (body && typeof body === 'object' ? body : {}) as Record<string, unknown>;
    const str = (k: string) => (typeof o[k] === 'string' ? (o[k] as string) : undefined);
    const extensions: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(o)) {
      if (!STANDARD.has(k)) extensions[k] = v;
    }
    return new ArchBoardProblem({
      status: typeof o.status === 'number' ? o.status : status,
      code: str('code') ?? CLIENT_ERROR.HTTP,
      title: str('title'),
      detail: str('detail'),
      type: str('type'),
      instance: str('instance'),
      extensions: str('code') ? extensions : { ...extensions, status },
    });
  }
}

export function isProblem(e: unknown): e is ArchBoardProblem {
  return e instanceof ArchBoardProblem;
}
