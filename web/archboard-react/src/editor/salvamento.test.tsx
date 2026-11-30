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
