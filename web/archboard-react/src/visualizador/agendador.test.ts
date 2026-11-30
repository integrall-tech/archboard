import { describe, expect, it, vi } from 'vitest';
import { DataScheduler, planCalls, type DataCall } from './agendador';
import type { DataResponse } from '../api/tipos';

const resposta = (n: number): DataResponse => ({ fields: [{ field: 'v' }], rows: [{ v: n }], meta: { cached: false, truncated: false, generatedAt: 'x' } });

function controlado() {
  const pendentes: { call: DataCall; signal: AbortSignal; ok: (r: DataResponse) => void; falha: (e: unknown) => void }[] = [];
  const fetch = vi.fn((call: DataCall, signal: AbortSignal) => new Promise<DataResponse>((ok, falha) => pendentes.push({ call, signal, ok, falha })));
  return { fetch, pendentes };
}
const tick = () => new Promise((r) => setTimeout(r, 0));

describe('agendador de dados (tarefa 3.3)', () => {
  // Cenário: Dois widgets, um dataset.
  it('dois widgets com o mesmo dataset e parâmetros fazem uma chamada', async () => {
    const calls = planCalls([
      { widgetId: 'w1', dataset: 'vendas.total', params: { periodo: { inicio: 'a', fim: 'b' }, filial: 'x' } },
      { widgetId: 'w2', dataset: 'vendas.total', params: { filial: 'x', periodo: { fim: 'b', inicio: 'a' } } },
      { widgetId: 'w3', dataset: 'vendas.total', params: { filial: 'y', periodo: { inicio: 'a', fim: 'b' } } },
    ]);
    expect(calls.map((c) => c.widgetIds)).toEqual([['w1', 'w2'], ['w3']]);

    const { fetch, pendentes } = controlado();
    const s = new DataScheduler(fetch);
    s.sync(calls);
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(s.get(calls[0]!.key)).toEqual({ status: 'loading' });
    pendentes[0]!.ok(resposta(1));
    await tick();
    expect(s.get(calls[0]!.key)).toMatchObject({ status: 'ok', response: resposta(1) });
  });

  it('na atualização mantém os dados anteriores e não duplica chamada em curso', async () => {
    const { fetch, pendentes } = controlado();
    const s = new DataScheduler(fetch);
    const calls = planCalls([{ widgetId: 'w1', dataset: 'd', params: {} }]);
    s.sync(calls);
    pendentes[0]!.ok(resposta(1));
    await tick();
    s.refresh();
    s.refresh();
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(s.get(calls[0]!.key)).toMatchObject({ status: 'ok', refreshing: true, response: resposta(1) });
    pendentes[1]!.ok(resposta(2));
    await tick();
    expect(s.get(calls[0]!.key)).toMatchObject({ status: 'ok', refreshing: false, response: resposta(2) });
  });

  it('chamada que sai do conjunto é cancelada e a resposta dela é ignorada', async () => {
    const { fetch, pendentes } = controlado();
    const s = new DataScheduler(fetch);
    const antes = planCalls([{ widgetId: 'w1', dataset: 'd', params: { f: 1 } }]);
    const depois = planCalls([{ widgetId: 'w1', dataset: 'd', params: { f: 2 } }]);
    s.sync(antes);
    s.sync(depois);
    expect(pendentes[0]!.signal.aborted).toBe(true);
    pendentes[0]!.ok(resposta(1));
    await tick();
    expect(s.get(antes[0]!.key)).toBeUndefined();
    expect(s.get(depois[0]!.key)).toEqual({ status: 'loading' });
  });

  it('erro fica na chamada; tentar de novo busca outra vez', async () => {
    const { fetch, pendentes } = controlado();
    const s = new DataScheduler(fetch);
    const calls = planCalls([{ widgetId: 'w1', dataset: 'd', params: {} }]);
    const ouvinte = vi.fn();
    s.subscribe(ouvinte);
    s.sync(calls);
    pendentes[0]!.falha(new Error('x'));
    await tick();
    expect(s.get(calls[0]!.key)?.status).toBe('error');
    s.retry(calls[0]!.key);
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(ouvinte).toHaveBeenCalled();
  });

  it('reset cancela tudo e o próximo sync recomeça', () => {
    const { fetch, pendentes } = controlado();
    const s = new DataScheduler(fetch);
    const calls = planCalls([{ widgetId: 'w1', dataset: 'd', params: {} }]);
    s.sync(calls);
    s.reset();
    expect(pendentes[0]!.signal.aborted).toBe(true);
    s.sync(calls);
    expect(fetch).toHaveBeenCalledTimes(2);
  });
});
