import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { startAutoRefresh } from './atualizacao';

function documento() {
  const alvo = new EventTarget() as EventTarget & { hidden: boolean };
  alvo.hidden = false;
  return {
    doc: alvo as unknown as Document,
    ocultar(h: boolean) { alvo.hidden = h; alvo.dispatchEvent(new Event('visibilitychange')); },
  };
}

describe('atualização automática (tarefa 3.4)', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('recarrega no intervalo do painel', () => {
    const { doc } = documento();
    const refresh = vi.fn();
    const parar = startAutoRefresh(300, refresh, doc);
    vi.advanceTimersByTime(299_000);
    expect(refresh).not.toHaveBeenCalled();
    vi.advanceTimersByTime(1_000);
    expect(refresh).toHaveBeenCalledTimes(1);
    vi.advanceTimersByTime(600_000);
    expect(refresh).toHaveBeenCalledTimes(3);
    parar();
    vi.advanceTimersByTime(600_000);
    expect(refresh).toHaveBeenCalledTimes(3);
  });

  // Cenário: Aba em segundo plano.
  it('com a aba oculta não chama; ao voltar, recarrega uma vez', () => {
    const { doc, ocultar } = documento();
    const refresh = vi.fn();
    startAutoRefresh(60, refresh, doc);
    ocultar(true);
    vi.advanceTimersByTime(10 * 60_000);
    expect(refresh).not.toHaveBeenCalled();
    ocultar(false);
    expect(refresh).toHaveBeenCalledTimes(1);
    ocultar(true);
    ocultar(false);
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it('aba oculta por menos que o intervalo não recarrega ao voltar', () => {
    const { doc, ocultar } = documento();
    const refresh = vi.fn();
    startAutoRefresh(60, refresh, doc);
    ocultar(true);
    vi.advanceTimersByTime(30_000);
    ocultar(false);
    expect(refresh).not.toHaveBeenCalled();
  });

  it('sem intervalo, não agenda nada', () => {
    const refresh = vi.fn();
    startAutoRefresh(undefined, refresh, documento().doc)();
    startAutoRefresh(0, refresh, documento().doc)();
    vi.advanceTimersByTime(1e9);
    expect(refresh).not.toHaveBeenCalled();
  });
});
