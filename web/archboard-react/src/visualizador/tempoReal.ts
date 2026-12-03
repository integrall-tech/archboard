// Canais de tempo real do visualizador (ADR-011 e adendo; add-http-and-stream-datasets, grupo 5). Um canal por
// dataset `stream`, compartilhado pelos widgets que o usam. Aplica `replace` (troca os dados) e `append`
// (acrescenta e guarda no máximo `window` linhas). Ao cair, reconecta com espera crescente e `Last-Event-ID`;
// recusa do servidor (403, 429…) não é repetida logo em seguida. Um por visualizador: nada global.
import { ArchBoardProblem, CLIENT_ERROR } from '../api/problema';
import type { StreamEvent } from '../api/sse';

/** Estado de um canal, para o widget. */
export interface ChannelState {
  /** `connecting` até o primeiro estado do servidor; `error` quando o servidor recusou o canal. */
  status: 'connecting' | 'connected' | 'reconnecting' | 'error';
  rows: readonly Readonly<Record<string, unknown>>[];
  /** A última entrega foi amostrada (acima do limite de mensagens do tenant). */
  sampled: boolean;
  /** Já recebeu o estado inicial (há dados para mostrar, mesmo que vazios). */
  received: boolean;
  updatedAt?: string;
  error?: unknown;
}

/** Abre o canal de um dataset e chama `onEvent` até o fim; rejeita com ArchBoardProblem na recusa. */
export type OpenChannel = (dataset: string, widgetId: string, onEvent: (e: StreamEvent) => void,
  options: { signal: AbortSignal; lastEventId?: string }) => Promise<void>;

const ESPERA_INICIAL_MS = 1000;
const ESPERA_MAXIMA_MS = 30_000;
/** Depois de uma recusa do servidor (limite, permissão), tenta de novo só bem mais tarde. */
const ESPERA_RECUSA_MS = 60_000;

interface Canal {
  dataset: string;
  widgetId: string;
  state: ChannelState;
  controle: AbortController;
  lastEventId?: string;
  espera: number;
  timer?: ReturnType<typeof setTimeout>;
}

export class StreamChannels {
  private canais = new Map<string, Canal>();
  private listeners = new Set<() => void>();
  private messageListeners = new Set<(dataset: string, rows: readonly Readonly<Record<string, unknown>>[]) => void>();
  private version = 0;

  constructor(private readonly open: OpenChannel, private readonly now: () => Date = () => new Date()) {}

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  getVersion = (): number => this.version;

  /**
   * Mensagens de cada entrega (nó `stream` do blueprint, add-blueprint 4.6): em `append`, as linhas novas, na
   * ordem em que chegaram; em `replace`, só a última linha, para um retrato inteiro não virar um disparo por linha.
   */
  onMessage(listener: (dataset: string, rows: readonly Readonly<Record<string, unknown>>[]) => void): () => void {
    this.messageListeners.add(listener);
    return () => this.messageListeners.delete(listener);
  }

  get(dataset: string): ChannelState | undefined {
    return this.canais.get(dataset)?.state;
  }

  /** Passa a valer este conjunto de datasets (com o widget que identifica o canal no servidor). */
  sync(entradas: readonly { dataset: string; widgetId: string }[]): void {
    const proximos = new Map(entradas.map((e) => [e.dataset, e.widgetId]));
    for (const [dataset, c] of this.canais) {
      if (!proximos.has(dataset)) {
        this.fechar(c);
        this.canais.delete(dataset);
      }
    }
    for (const [dataset, widgetId] of proximos) {
      if (!this.canais.has(dataset)) {
        const c: Canal = { dataset, widgetId, controle: new AbortController(), espera: ESPERA_INICIAL_MS,
          state: { status: 'connecting', rows: [], sampled: false, received: false } };
        this.canais.set(dataset, c);
        this.conectar(c);
      }
    }
    this.mudou();
  }

  /** Fecha tudo (o visualizador saiu). */
  reset(): void {
    for (const c of this.canais.values()) this.fechar(c);
    this.canais.clear();
    this.mudou();
  }

  private fechar(c: Canal): void {
    c.controle.abort();
    if (c.timer) clearTimeout(c.timer);
  }

  private conectar(c: Canal): void {
    const controle = new AbortController();
    c.controle = controle;
    this.open(c.dataset, c.widgetId, (e) => this.evento(c, e), { signal: controle.signal, lastEventId: c.lastEventId })
      .then(() => { if (!controle.signal.aborted) this.cair(c); })
      .catch((erro: unknown) => {
        if (controle.signal.aborted) return;
        const recusa = erro instanceof ArchBoardProblem && erro.status >= 400 && erro.code !== CLIENT_ERROR.NETWORK;
        if (recusa) {
          this.atualizar(c, { ...c.state, status: 'error', error: erro });
          c.timer = setTimeout(() => this.conectar(c), ESPERA_RECUSA_MS);
        } else {
          this.cair(c);
        }
      });
  }

  /** Canal caiu (rede ou servidor fechou): mantém os dados, avisa e tenta de novo. */
  private cair(c: Canal): void {
    if (c.controle.signal.aborted) return;
    this.atualizar(c, { ...c.state, status: 'reconnecting' });
    c.timer = setTimeout(() => this.conectar(c), c.espera);
    c.espera = Math.min(c.espera * 2, ESPERA_MAXIMA_MS);
  }

  private evento(c: Canal, e: StreamEvent): void {
    if (e.event === 'status') {
      const estado = (e.data as { state?: string } | null)?.state;
      if (estado === 'connected') c.espera = ESPERA_INICIAL_MS;
      // "limited" chega como status; a amostragem aparece pelo `sampled` da entrega seguinte.
      if (estado === 'connected' || estado === 'reconnecting') this.atualizar(c, { ...c.state, status: estado, error: undefined });
      return;
    }
    if (e.event !== 'data') return;
    if (e.id) c.lastEventId = e.id;
    const d = (e.data ?? {}) as { mode?: string; window?: number; reset?: boolean; rows?: Record<string, unknown>[]; sampled?: boolean };
    const novas = Array.isArray(d.rows) ? d.rows : [];
    const janela = typeof d.window === 'number' && d.window > 0 ? d.window : 1;
    const rows = d.mode === 'append' && !d.reset ? [...c.state.rows, ...novas].slice(-janela) : novas.slice(-janela);
    // Dados chegando: o canal está de pé, mesmo que o estado do servidor ainda não tenha vindo (depois de uma recusa).
    const status = c.state.status === 'connecting' || c.state.status === 'error' ? 'connected' : c.state.status;
    this.atualizar(c, { ...c.state, status, rows,
      sampled: d.sampled === true, received: true, updatedAt: this.now().toISOString(), error: undefined });
    const mensagens = d.mode === 'append' ? novas : novas.slice(-1);
    if (mensagens.length > 0) for (const l of this.messageListeners) l(c.dataset, mensagens);
  }

  private atualizar(c: Canal, state: ChannelState): void {
    c.state = state;
    this.mudou();
  }

  private mudou(): void {
    this.version++;
    for (const l of this.listeners) l();
  }
}
