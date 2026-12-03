// Canais de tempo real do visualizador (spec realtime-data, "Modos de entrega"; ADR-011, adendo).
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ArchBoardProblem } from '../api/problema';
import type { StreamEvent } from '../api/sse';
import { StreamChannels, type OpenChannel } from './tempoReal';

/** Canal falso: guarda as aberturas e deixa o teste mandar eventos e encerrar. */
function falso() {
  const aberturas: { dataset: string; widgetId: string; lastEventId?: string; emitir: (e: StreamEvent) => void; fim: (erro?: unknown) => void }[] = [];
  const open: OpenChannel = (dataset, widgetId, onEvent, opts) => new Promise<void>((resolve, reject) => {
    aberturas.push({ dataset, widgetId, lastEventId: opts.lastEventId, emitir: onEvent, fim: (erro) => (erro ? reject(erro) : resolve()) });
  });
  return { open, aberturas };
}

const dados = (id: string, rows: unknown[], extra: Record<string, unknown> = {}): StreamEvent =>
  ({ id, event: 'data', data: { mode: 'replace', window: 1, reset: true, rows, sampled: false, ...extra } });

beforeEach(() => { vi.useFakeTimers(); });
afterEach(() => { vi.useRealTimers(); });

describe('canais de tempo real', () => {
  it('replace troca os dados; estado conectado; um canal por dataset', () => {
    const f = falso();
    const c = new StreamChannels(f.open);
    c.sync([{ dataset: 'pedidos', widgetId: 'w1' }]);
    c.sync([{ dataset: 'pedidos', widgetId: 'w1' }]);
    expect(f.aberturas).toHaveLength(1);
    expect(c.get('pedidos')).toMatchObject({ status: 'connecting', received: false });
    f.aberturas[0]!.emitir({ event: 'status', data: { state: 'connected' } });
    f.aberturas[0]!.emitir(dados('1', [{ pedidos: 1 }]));
    f.aberturas[0]!.emitir(dados('2', [{ pedidos: 2 }]));
    expect(c.get('pedidos')).toMatchObject({ status: 'connected', received: true, rows: [{ pedidos: 2 }] });
  });

  // Cenário: Janela cheia — append com janela de 60 recebe o ponto 61 e mostra os 60 mais recentes.
  it('append acrescenta e guarda no máximo a janela; reset troca tudo', () => {
    const f = falso();
    const c = new StreamChannels(f.open);
    c.sync([{ dataset: 's', widgetId: 'w1' }]);
    const a = f.aberturas[0]!;
    a.emitir(dados('1', Array.from({ length: 60 }, (_, i) => ({ v: i + 1 })), { mode: 'append', window: 60 }));
    a.emitir(dados('2', [{ v: 61 }], { mode: 'append', window: 60, reset: false }));
    const rows = c.get('s')!.rows;
    expect(rows).toHaveLength(60);
    expect(rows[0]).toEqual({ v: 2 });
    expect(rows[59]).toEqual({ v: 61 });
    a.emitir(dados('3', [{ v: 100 }], { mode: 'append', window: 60, reset: true }));
    expect(c.get('s')!.rows).toEqual([{ v: 100 }]);
  });

  it('queda: mantém os dados, avisa reconnecting e reconecta com Last-Event-ID e espera crescente', async () => {
    const f = falso();
    const c = new StreamChannels(f.open);
    c.sync([{ dataset: 's', widgetId: 'w1' }]);
    f.aberturas[0]!.emitir(dados('7', [{ v: 1 }]));
    f.aberturas[0]!.fim(new ArchBoardProblem({ status: 0, code: 'client.network' }));
    await vi.advanceTimersByTimeAsync(0);
    expect(c.get('s')).toMatchObject({ status: 'reconnecting', rows: [{ v: 1 }] });
    await vi.advanceTimersByTimeAsync(1000);
    expect(f.aberturas).toHaveLength(2);
    expect(f.aberturas[1]!.lastEventId).toBe('7');
    // Servidor fechou o canal (fim normal): de novo, agora com 2 s de espera.
    f.aberturas[1]!.fim();
    await vi.advanceTimersByTimeAsync(1999);
    expect(f.aberturas).toHaveLength(2);
    await vi.advanceTimersByTimeAsync(1);
    expect(f.aberturas).toHaveLength(3);
  });

  it('recusa do servidor vira erro e não é repetida logo; amostragem marcada', async () => {
    const f = falso();
    const c = new StreamChannels(f.open);
    c.sync([{ dataset: 's', widgetId: 'w1' }]);
    f.aberturas[0]!.fim(new ArchBoardProblem({ status: 429, code: 'stream.limit.subscriptions' }));
    await vi.advanceTimersByTimeAsync(0);
    expect(c.get('s')).toMatchObject({ status: 'error' });
    await vi.advanceTimersByTimeAsync(30_000);
    expect(f.aberturas).toHaveLength(1);
    await vi.advanceTimersByTimeAsync(30_000);
    expect(f.aberturas).toHaveLength(2);
    f.aberturas[1]!.emitir(dados('1', [{ v: 1 }], { sampled: true }));
    expect(c.get('s')).toMatchObject({ sampled: true, status: 'connected' });
  });

  it('dataset que sai do painel fecha o canal; reset fecha tudo', () => {
    const sinais: AbortSignal[] = [];
    const c = new StreamChannels((_d, _w, _e, opts) => { sinais.push(opts.signal); return new Promise(() => {}); });
    c.sync([{ dataset: 'a', widgetId: 'w1' }, { dataset: 'b', widgetId: 'w2' }]);
    c.sync([{ dataset: 'b', widgetId: 'w2' }]);
    expect(sinais.map((s) => s.aborted)).toEqual([true, false]);
    expect(c.get('a')).toBeUndefined();
    c.reset();
    expect(sinais[1]!.aborted).toBe(true);
  });

  // Nó `stream` do blueprint (add-blueprint 4.6): mensagens a partir das entregas do canal, sem outro canal.
  it('mensagens: append entrega cada linha nova; replace só a última; sem linhas, nada', () => {
    const f = falso();
    const c = new StreamChannels(f.open);
    const recebidas: [string, unknown[]][] = [];
    const sair = c.onMessage((dataset, rows) => recebidas.push([dataset, [...rows]]));
    c.sync([{ dataset: 's', widgetId: 'w1' }]);
    f.aberturas[0]!.emitir(dados('1', [{ v: 1 }, { v: 2 }], { mode: 'append', window: 10, reset: false }));
    f.aberturas[0]!.emitir(dados('2', [{ v: 3 }, { v: 4 }]));
    f.aberturas[0]!.emitir(dados('3', []));
    expect(recebidas).toEqual([['s', [{ v: 1 }, { v: 2 }]], ['s', [{ v: 4 }]]]);
    sair();
    f.aberturas[0]!.emitir(dados('4', [{ v: 5 }]));
    expect(recebidas).toHaveLength(2);
    expect(f.aberturas).toHaveLength(1);
  });
});
