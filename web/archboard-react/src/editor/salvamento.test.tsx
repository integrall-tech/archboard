import { StrictMode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';
import { ArchBoardProblem } from '../api/problema';
import type { Dashboard } from '../modelo';
import { createEditorStore } from './store';
import { renameDashboard } from './comandos';
import { MAX_RETRY_MS, parseDuration, useAutosave } from './salvamento';

const painel: Dashboard = { schemaVersion: 1, name: 'Vendas', layout: { mode: 'grid' }, widgets: [] };
const conflito = () => new ArchBoardProblem({ status: 409, code: 'dashboard.conflict' });

describe('parseDuration', () => {
  it('lê as durações do catálogo', () => {
    expect([parseDuration('5s', 1), parseDuration('500ms', 1), parseDuration('2m', 1), parseDuration(250, 1), parseDuration('x', 7)])
      .toEqual([5000, 500, 120000, 250, 7]);
  });
});

describe('useAutosave', () => {
  afterEach(() => vi.useRealTimers());

  it('grava uma vez depois da espera, com o último documento', async () => {
    vi.useFakeTimers();
    const store = createEditorStore(painel);
    const save = vi.fn(async (_d: Dashboard) => {});
    const { result } = renderHook(() => useAutosave({ store, save, delayMs: 1000 }));
    act(() => { store.execute(renameDashboard('A')); });
    act(() => { vi.advanceTimersByTime(500); store.execute(renameDashboard('B')); });
    expect(result.current.status).toBe('pending');
    await act(async () => { vi.advanceTimersByTime(999); });
    expect(save).not.toHaveBeenCalled();
    await act(async () => { vi.advanceTimersByTime(1); });
    expect(save).toHaveBeenCalledTimes(1);
    expect(save.mock.calls[0]![0].name).toBe('B');
    expect(result.current.status).toBe('saved');
    expect(store.getState().savedVersion).toBe(store.getState().version);
  });

  // Cenário: Falha de rede — estado de erro, alterações em memória e nova tentativa.
  it('falha mostra erro, mantém o documento e tenta de novo com espera crescente', async () => {
    vi.useFakeTimers();
    const store = createEditorStore(painel);
    let falhas = 2;
    const save = vi.fn(async () => { if (falhas-- > 0) throw new ArchBoardProblem({ status: 0, code: 'client.network' }); });
    const { result } = renderHook(() => useAutosave({ store, save, delayMs: 1000 }));
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { vi.advanceTimersByTime(1000); });
    expect(result.current.status).toBe('error');
    expect(store.getState().doc.name).toBe('A');
    await act(async () => { vi.advanceTimersByTime(2000); });
    expect(save).toHaveBeenCalledTimes(2);
    await act(async () => { vi.advanceTimersByTime(4000); });
    expect(save).toHaveBeenCalledTimes(3);
    expect(result.current.status).toBe('saved');
  });

  it('a espera entre tentativas não passa do teto', async () => {
    vi.useFakeTimers();
    const store = createEditorStore(painel);
    const save = vi.fn(async () => { throw new ArchBoardProblem({ status: 500, code: 'internal' }); });
    renderHook(() => useAutosave({ store, save, delayMs: 40_000 }));
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { vi.advanceTimersByTime(40_000); });
    await act(async () => { vi.advanceTimersByTime(MAX_RETRY_MS); });
    expect(save).toHaveBeenCalledTimes(2);
  });

  // Cenário: Duas abas — conflito para o salvamento e não sobrescreve.
  it('conflito para o salvamento; novas alterações não gravam até recarregar', async () => {
    vi.useFakeTimers();
    const store = createEditorStore(painel);
    const save = vi.fn(async () => { throw conflito(); });
    const { result } = renderHook(() => useAutosave({ store, save, delayMs: 100 }));
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { vi.advanceTimersByTime(100); });
    expect(result.current.status).toBe('conflict');
    act(() => { store.execute(renameDashboard('B')); });
    await act(async () => { vi.advanceTimersByTime(10_000); });
    expect(save).toHaveBeenCalledTimes(1);
    expect(store.getState().doc.name).toBe('B');
    act(() => { store.reset(painel); result.current.resolved(); });
    expect(result.current.status).toBe('saved');
  });

  it('salvar agora não espera', async () => {
    const store = createEditorStore(painel);
    const save = vi.fn(async () => {});
    const { result } = renderHook(() => useAutosave({ store, save, delayMs: 60_000 }));
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { await result.current.saveNow(); });
    expect(save).toHaveBeenCalledTimes(1);
  });
});

// Spec designer, "Fechar o editor sem perder alterações".
describe('fechar o editor', () => {
  const tique = () => act(async () => { await new Promise((r) => setTimeout(r, 0)); });
  const montar = (save: (d: Dashboard) => Promise<void>, delayMs = 60_000) => {
    const store = createEditorStore(painel);
    return { store, ...renderHook(() => useAutosave({ store, save, delayMs })) };
  };
  const recarregar = () => {
    const e = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(e);
    return e.defaultPrevented;
  };

  it('desmontado antes da espera: grava uma vez, com a última alteração', async () => {
    const save = vi.fn(async (_d: Dashboard) => {});
    const { store, unmount } = montar(save);
    act(() => { store.execute(renameDashboard('A')); store.execute(renameDashboard('B')); });
    unmount();
    await tique();
    expect(save.mock.calls.map(([d]) => d.name)).toEqual(['B']);
  });

  it('desmontado durante uma gravação: grava a alteração nova quando ela termina', async () => {
    const fim: (() => void)[] = [];
    const save = vi.fn((_d: Dashboard) => new Promise<void>((ok) => { fim.push(ok); }));
    const { store, result, unmount } = montar(save);
    act(() => { store.execute(renameDashboard('A')); });
    act(() => { void result.current.saveNow(); });
    act(() => { store.execute(renameDashboard('B')); });
    unmount();
    await tique();
    expect(save).toHaveBeenCalledTimes(1);
    fim[0]!();
    await tique();
    expect(save.mock.calls.map(([d]) => d.name)).toEqual(['A', 'B']);
    fim[1]!();
    await tique();
    expect(save).toHaveBeenCalledTimes(2);
  });

  it('desmontado e a gravação falha: não fica tentando', async () => {
    const save = vi.fn(async () => { throw new ArchBoardProblem({ status: 0, code: 'client.network' }); });
    const { store, unmount } = montar(save, 1);
    act(() => { store.execute(renameDashboard('A')); });
    unmount();
    await act(async () => { await new Promise((r) => setTimeout(r, 30)); });
    expect(save).toHaveBeenCalledTimes(1);
  });

  it('desmontado sem alteração, em conflito ou depois de sair sem salvar: não grava', async () => {
    const ok = vi.fn(async () => {});
    montar(ok).unmount();

    const emConflito = vi.fn(async () => { throw conflito(); });
    const c = montar(emConflito);
    act(() => { c.store.execute(renameDashboard('A')); });
    await act(async () => { expect(await c.result.current.saveBeforeExit()).toBe(false); });
    c.unmount();

    const d = montar(ok);
    act(() => { d.store.execute(renameDashboard('A')); });
    act(() => { d.result.current.discard(); });
    d.unmount();
    await tique();
    expect(ok).not.toHaveBeenCalled();
    expect(emConflito).toHaveBeenCalledTimes(1);
  });

  it('em StrictMode a remontagem do React não grava nem desliga o salvamento', async () => {
    const save = vi.fn(async (_d: Dashboard) => {});
    const store = createEditorStore(painel);
    renderHook(() => useAutosave({ store, save, delayMs: 1 }), { wrapper: StrictMode });
    await tique();
    expect(save).not.toHaveBeenCalled();
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { await new Promise((r) => setTimeout(r, 20)); });
    expect(save).toHaveBeenCalledTimes(1);
  });

  it('sair espera a gravação em andamento e diz se gravou', async () => {
    let falha = true;
    const save = vi.fn(async () => { if (falha) throw new ArchBoardProblem({ status: 0, code: 'client.network' }); });
    const { store, result } = montar(save);
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { expect(await result.current.saveBeforeExit()).toBe(false); });
    falha = false;
    await act(async () => { expect(await result.current.saveBeforeExit()).toBe(true); });
    expect(save).toHaveBeenCalledTimes(2);
  });

  it('alteração feita enquanto o sair grava também é gravada', async () => {
    const store = createEditorStore(painel);
    let n = 0;
    const save = vi.fn(async (_d: Dashboard) => { if (n++ === 0) store.execute(renameDashboard('B')); });
    const { result } = renderHook(() => useAutosave({ store, save, delayMs: 60_000 }));
    act(() => { store.execute(renameDashboard('A')); });
    await act(async () => { expect(await result.current.saveBeforeExit()).toBe(true); });
    expect(save.mock.calls.map(([d]) => d.name)).toEqual(['A', 'B']);
  });

  it('recarregar a página pede confirmação só com alteração pendente', async () => {
    const { store, result } = montar(vi.fn(async () => {}));
    expect(recarregar()).toBe(false);
    act(() => { store.execute(renameDashboard('A')); });
    expect(recarregar()).toBe(true);
    await act(async () => { await result.current.saveNow(); });
    expect(recarregar()).toBe(false);
  });
});
