// Agendador de dados do visualizador (tarefa 3.3; spec viewer, "Chamadas de dados compartilhadas").
// Uma chamada /data por (dataset, parâmetros), compartilhada pelos widgets que a usam. Um por
// visualizador: nada global. Na atualização, os widgets continuam com os dados anteriores até chegar
// a resposta nova.
import type { DataResponse } from '../api/tipos';
import { callKey } from './chave';

export interface DataCall {
  key: string;
  dataset: string;
  params: Record<string, unknown>;
  /** Widgets que recebem o resultado; o primeiro identifica a chamada no servidor. */
  widgetIds: string[];
}

export type CallEntry =
  | { status: 'loading' }
  | { status: 'ok'; response: DataResponse; updatedAt: string; refreshing: boolean }
  | { status: 'error'; error: unknown; updatedAt: string };

export type FetchCall = (call: DataCall, signal: AbortSignal) => Promise<DataResponse>;

/** Junta os widgets pela chave da chamada. */
export function planCalls(bindings: readonly { widgetId: string; dataset: string; params: Record<string, unknown> }[]): DataCall[] {
  const calls = new Map<string, DataCall>();
  for (const b of bindings) {
    const key = callKey(b.dataset, b.params);
    const call = calls.get(key);
    if (call) call.widgetIds.push(b.widgetId);
    else calls.set(key, { key, dataset: b.dataset, params: b.params, widgetIds: [b.widgetId] });
  }
  return [...calls.values()];
}

export class DataScheduler {
  private calls = new Map<string, DataCall>();
  private entries = new Map<string, CallEntry>();
  private inFlight = new Map<string, AbortController>();
  private listeners = new Set<() => void>();
  private version = 0;

  constructor(private readonly fetchCall: FetchCall, private readonly now: () => Date = () => new Date()) {}

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  /** Muda a cada alteração: serve de instantâneo para o React. */
  getVersion = (): number => this.version;

  get(key: string): CallEntry | undefined {
    return this.entries.get(key);
  }

  /** Passa a valer este conjunto de chamadas: busca as novas, descarta e cancela as que saíram. */
  sync(calls: readonly DataCall[]): void {
    const next = new Map(calls.map((c) => [c.key, c]));
    let changed = false;
    for (const key of this.calls.keys()) {
      if (!next.has(key)) {
        this.inFlight.get(key)?.abort();
        this.inFlight.delete(key);
        this.entries.delete(key);
        changed = true;
      }
    }
    this.calls = next;
    for (const call of calls) {
      if (!this.entries.has(call.key)) {
        this.start(call);
        changed = true;
      }
    }
    if (changed) this.emit();
  }

  /** Busca tudo de novo, uma vez por chamada; as que já estão em curso seguem. */
  refresh(): void {
    for (const call of this.calls.values()) {
      if (!this.inFlight.has(call.key)) this.start(call);
    }
    this.emit();
  }

  retry(key: string): void {
    const call = this.calls.get(key);
    if (call && !this.inFlight.has(key)) {
      this.start(call);
      this.emit();
    }
  }

  /**
   * Cancela o que está em curso e esquece as chamadas. Continua utilizável: no StrictMode o React
   * desmonta e remonta os efeitos, e o próximo `sync` recomeça.
   */
  reset(): void {
    for (const c of this.inFlight.values()) c.abort();
    this.inFlight.clear();
    this.calls.clear();
    this.entries.clear();
  }

  private start(call: DataCall): void {
    const controller = new AbortController();
    this.inFlight.set(call.key, controller);
    const previous = this.entries.get(call.key);
    this.entries.set(call.key, previous?.status === 'ok' ? { ...previous, refreshing: true } : { status: 'loading' });

    this.fetchCall(call, controller.signal).then(
      (response) => this.settle(call.key, controller, { status: 'ok', response, updatedAt: this.now().toISOString(), refreshing: false }),
      (error) => this.settle(call.key, controller, { status: 'error', error, updatedAt: this.now().toISOString() }),
    );
  }

  private settle(key: string, controller: AbortController, entry: CallEntry): void {
    // Resposta de chamada cancelada ou substituída não vale mais.
    if (controller.signal.aborted || this.inFlight.get(key) !== controller) return;
    this.inFlight.delete(key);
    this.entries.set(key, entry);
    this.emit();
  }

  private emit(): void {
    this.version++;
    for (const l of this.listeners) l();
  }
}
