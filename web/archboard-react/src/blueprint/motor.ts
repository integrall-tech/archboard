// Motor de execução do blueprint no visualizador (add-blueprint, tarefas 4.1 e 4.2; RFC-004, seção 1.3). Não
// conhece React nem o visualizador: recebe disparos (evento de widget, tick de temporizador, mensagem de tempo
// real, popup fechado), percorre o grafo e pede os efeitos por `MotorEffects`. Cada entrega de valor a uma porta
// de entrada é um passo; um disparo que passa de `maxSteps` para ali, e o painel continua utilizável.
import { compilar, ErroDeExpressao, LIMITES_PADRAO, type Expressao, type Limites, type Valor } from './expressoes';
import { splitEnd, type BlueprintEdge, type BlueprintNode } from './grafo';
import type { Dashboard } from '../modelo';

/** Destino de navegação entregue ao hospedeiro (`onNavigate`); quem navega é ele. */
export type NavigateRequest =
  | { kind: 'route'; route: string; params: Record<string, Valor> }
  | { kind: 'dashboard'; slot: string; variables: Record<string, Valor> };

/** Popup a abrir: grupo do painel (`popupOnly`) ou outro painel publicado por slot. */
export type PopupRequest =
  | { kind: 'group'; nodeId: string; widgetId: string }
  | { kind: 'dashboard'; nodeId: string; slot: string; variables: Record<string, Valor> };

/** Linha do console de depuração (tarefa 4.3). */
export type MotorLog =
  | { type: 'step'; trigger: number; node: string; port: string; value: Valor }
  | { type: 'error'; trigger: number; node: string; reason: string; position?: number }
  | { type: 'limit'; trigger: number; node: string; limit: number };

/** O que o visualizador faz quando o grafo pede. */
export interface MotorEffects {
  /** Variáveis globais atuais. */
  variables(): Readonly<Record<string, Valor>>;
  setVariable(key: string, value: Valor): void;
  /** Ação de widget; `recarregar` busca de novo os dados dele. */
  widgetAction(widgetId: string, action: string, value: Valor): void;
  visibility(widgetIds: readonly string[], mode: 'show' | 'hide' | 'toggle'): void;
  openPopup(request: PopupRequest): void;
  closePopup(nodeId: string): void;
  navigate(request: NavigateRequest): void;
  log?(entry: MotorLog): void;
}

export interface MotorOptions {
  /** `blueprint.max-steps`. */
  maxSteps: number;
  limits?: Limites;
  /** Relógio dos temporizadores; nos testes, um falso. */
  timers?: { set(fn: () => void, ms: number): unknown; clear(handle: unknown): void };
}

/** Passos por disparo quando o parâmetro do tenant não chega (RFC-005: `blueprint.max-steps`). */
export const DEFAULT_MAX_STEPS = 200;

type Pending = { node: string; port: string; value: Valor };

class LimitReached extends Error {}

const toValor = (v: unknown): Valor => {
  if (v === undefined) return null;
  try { return JSON.parse(JSON.stringify(v)) as Valor; } catch { return null; }
};

export class BlueprintMotor {
  private readonly nodes = new Map<string, BlueprintNode>();
  /** "nó:porta" de saída → entradas ligadas. */
  private readonly out = new Map<string, { node: string; port: string }[]>();
  private readonly compiled = new Map<string, Expressao | ErroDeExpressao>();
  private readonly running = new Map<string, unknown>();
  private readonly timers: NonNullable<MotorOptions['timers']>;
  private readonly limits: Limites;
  private trigger = 0;
  private disposed = false;

  constructor(doc: Dashboard, private readonly effects: MotorEffects, private readonly options: MotorOptions) {
    this.limits = options.limits ?? LIMITES_PADRAO;
    this.timers = options.timers ?? { set: (fn, ms) => setInterval(fn, ms), clear: (h) => clearInterval(h as ReturnType<typeof setInterval>) };
    for (const n of doc.blueprint?.nodes ?? []) this.nodes.set(n.id, n);
    const edges: readonly BlueprintEdge[] = doc.blueprint?.edges ?? [];
    for (const e of edges) {
      const a = splitEnd(e.from);
      const b = splitEnd(e.to);
      if (!a || !b || !this.nodes.has(a.node) || !this.nodes.has(b.node)) continue;
      const k = `${a.node}:${a.port}`;
      this.out.set(k, [...(this.out.get(k) ?? []), b]);
    }
    // Temporizador sem nada ligado a `start` começa com o painel; com `start` ligado, espera o sinal.
    const started = new Set(edges.map((e) => splitEnd(e.to)).filter((b) => b?.port === 'start').map((b) => b!.node));
    for (const n of this.nodes.values()) if (n.kind === 'timer' && !started.has(n.id)) this.startTimer(n);
  }

  /** Evento de um widget: dispara as saídas de mesmo nome dos nós `widget` que apontam para ele. */
  widgetEvent(widgetId: string, event: string, payload?: unknown): void {
    const sources = [...this.nodes.values()].filter((n) => n.kind === 'widget' && n.ref === widgetId);
    if (sources.length > 0) this.run(sources.map((n) => ({ node: n.id, port: event })), toValor(payload));
  }

  /** Mensagem de tempo real do widget: os nós `stream` que apontam para ele emitem `message`. */
  streamMessage(widgetId: string, row: unknown): void {
    const sources = [...this.nodes.values()].filter((n) => n.kind === 'stream' && n.ref === widgetId);
    if (sources.length > 0) this.run(sources.map((n) => ({ node: n.id, port: 'message' })), toValor(row));
  }

  /** O popup aberto pelo nó fechou: emite `closed`. */
  popupClosed(nodeId: string): void {
    if (this.nodes.get(nodeId)?.kind === 'popup') this.run([{ node: nodeId, port: 'closed' }], null);
  }

  /** Para os temporizadores; o motor não dispara mais. */
  dispose(): void {
    this.disposed = true;
    for (const h of this.running.values()) this.timers.clear(h);
    this.running.clear();
  }

  // -------------------------------------------------------------------------------------------------------

  private startTimer(n: BlueprintNode): void {
    if (this.running.has(n.id) || this.disposed) return;
    const seconds = Math.max(1, n.intervalSeconds ?? 60);
    this.running.set(n.id, this.timers.set(() => this.run([{ node: n.id, port: 'tick' }], null), seconds * 1000));
  }

  private stopTimer(id: string): void {
    const h = this.running.get(id);
    if (h !== undefined) { this.timers.clear(h); this.running.delete(id); }
  }

  /** Um disparo: as saídas iniciais e tudo o que elas alcançam, em largura, até `maxSteps` passos. */
  private run(outputs: { node: string; port: string }[], value: Valor): void {
    if (this.disposed) return;
    const trigger = ++this.trigger;
    const queue: Pending[] = [];
    for (const o of outputs) this.emit(queue, o.node, o.port, value);
    let steps = 0;
    try {
      while (queue.length > 0) {
        const p = queue.shift()!;
        if (++steps > this.options.maxSteps) {
          this.effects.log?.({ type: 'limit', trigger, node: p.node, limit: this.options.maxSteps });
          throw new LimitReached();
        }
        this.effects.log?.({ type: 'step', trigger, node: p.node, port: p.port, value: p.value });
        this.deliver(queue, trigger, p);
      }
    } catch (e) {
      if (!(e instanceof LimitReached)) throw e;
    }
  }

  private emit(queue: Pending[], node: string, port: string, value: Valor): void {
    for (const to of this.out.get(`${node}:${port}`) ?? []) queue.push({ node: to.node, port: to.port, value });
  }

  /** Avalia a expressão do nó; erro vai ao console e interrompe só aquele ramo. */
  private evaluate(trigger: number, node: string, text: string, valor: Valor): { ok: true; value: Valor } | { ok: false } {
    let c = this.compiled.get(text);
    if (!c) {
      try { c = compilar(text, this.limits); } catch (e) { c = e instanceof ErroDeExpressao ? e : new ErroDeExpressao('validacao', 'sintaxe'); }
      this.compiled.set(text, c);
    }
    if (c instanceof ErroDeExpressao) {
      this.effects.log?.({ type: 'error', trigger, node, reason: c.motivo, position: c.posicao });
      return { ok: false };
    }
    try {
      return { ok: true, value: c.avaliar({ valor, variaveis: this.effects.variables() }, this.limits) };
    } catch (e) {
      if (!(e instanceof ErroDeExpressao)) throw e;
      this.effects.log?.({ type: 'error', trigger, node, reason: e.motivo, position: e.posicao });
      return { ok: false };
    }
  }

  private evaluateMap(trigger: number, node: string, map: Record<string, string> | undefined, valor: Valor): Record<string, Valor> | undefined {
    const out: Record<string, Valor> = {};
    for (const [k, text] of Object.entries(map ?? {})) {
      const r = this.evaluate(trigger, node, text, valor);
      if (!r.ok) return undefined;
      out[k] = r.value;
    }
    return out;
  }

  private deliver(queue: Pending[], trigger: number, p: Pending): void {
    const n = this.nodes.get(p.node);
    if (!n) return;
    switch (n.kind) {
      case 'widget':
        if (n.ref) this.effects.widgetAction(n.ref, p.port, p.value);
        return;
      case 'condition': {
        const r = this.evaluate(trigger, n.id, n.expr ?? '', p.value);
        // Segue por `true` só com resultado exatamente verdadeiro; o valor que segue é o que chegou.
        if (r.ok) this.emit(queue, n.id, r.value === true ? 'true' : 'false', p.value);
        return;
      }
      case 'transform': {
        const r = this.evaluate(trigger, n.id, n.expr ?? '', p.value);
        if (r.ok) this.emit(queue, n.id, 'out', r.value);
        return;
      }
      case 'variable': {
        let value = p.value;
        if (n.expr) {
          const r = this.evaluate(trigger, n.id, n.expr, p.value);
          if (!r.ok) return;
          value = r.value;
        }
        if (n.key) this.effects.setVariable(n.key, value);
        this.emit(queue, n.id, 'changed', value);
        return;
      }
      case 'timer':
        if (p.port === 'start') this.startTimer(n);
        else if (p.port === 'stop') this.stopTimer(n.id);
        return;
      case 'visibility':
        if (p.port === 'show' || p.port === 'hide' || p.port === 'toggle') this.effects.visibility(n.targets ?? [], p.port);
        return;
      case 'popup': {
        if (p.port === 'close') { this.effects.closePopup(n.id); return; }
        const t = n.target;
        if (p.port !== 'open' || !t) return;
        if (t.type === 'group' && t.ref) this.effects.openPopup({ kind: 'group', nodeId: n.id, widgetId: t.ref });
        else if (t.type === 'dashboard' && t.slot) {
          const variables = this.evaluateMap(trigger, n.id, t.variables, p.value);
          if (variables) this.effects.openPopup({ kind: 'dashboard', nodeId: n.id, slot: t.slot, variables });
        }
        return;
      }
      case 'navigate': {
        const t = n.target;
        if (p.port !== 'go' || !t) return;
        if (t.type === 'route' && t.route) {
          const params = this.evaluateMap(trigger, n.id, t.params, p.value);
          if (params) this.effects.navigate({ kind: 'route', route: t.route, params });
        } else if (t.type === 'dashboard' && t.slot) {
          const variables = this.evaluateMap(trigger, n.id, t.variables, p.value);
          if (variables) this.effects.navigate({ kind: 'dashboard', slot: t.slot, variables });
        }
        return;
      }
      case 'stream':
        return;
    }
  }
}
