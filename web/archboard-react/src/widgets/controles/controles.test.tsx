import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { DashboardWidget } from '../../modelo';
import { SEARCH_DEBOUNCE_MS } from './controles';

const w = (type: string, props: Record<string, unknown>): DashboardWidget => ({ id: 'c', type, typeVersion: 1, placement: {}, props });
const exibir = async (wd: DashboardWidget, onEvent = vi.fn()) => {
  render(comProvider(<WidgetFrame widget={wd} data={{ status: 'none' }} theme={TEMA} onEvent={onEvent} />, builtinWidgets));
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
  return onEvent;
};

describe('controles', () => {
  afterEach(() => vi.useRealTimers());

  it('button com variável emite change com o valor fixo; sem variável, só click', async () => {
    const com = await exibir(w('button', { label: 'Londrina', variable: 'filial', value: 'ldb' }));
    fireEvent.click(screen.getByRole('button', { name: 'Londrina' }));
    expect(com).toHaveBeenCalledWith('c', 'change', 'ldb');
    screen.getByRole('button').remove();
  });

  it('button sem variável emite click para o blueprint', async () => {
    const sem = await exibir(w('button', { label: 'Detalhar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Detalhar' }));
    expect(sem).toHaveBeenCalledWith('c', 'click', undefined);
  });

  it('switch emite change com true ou false', async () => {
    const onEvent = await exibir(w('switch', { label: 'Só ativos', variable: 'ativos', value: false }));
    fireEvent.click(screen.getByRole('switch', { name: 'Só ativos' }));
    expect(onEvent).toHaveBeenCalledWith('c', 'change', true);
  });

  // Cenário: Busca — um único change 300 ms depois da última tecla.
  it('search espera 300 ms depois da última tecla e emite um change só', async () => {
    const onEvent = await exibir(w('search', { label: 'Vendedor', variable: 'vendedor', value: '' }));
    vi.useFakeTimers();
    const input = screen.getByLabelText('Vendedor');
    fireEvent.change(input, { target: { value: 'A' } });
    act(() => { vi.advanceTimersByTime(100); });
    fireEvent.change(input, { target: { value: 'An' } });
    act(() => { vi.advanceTimersByTime(100); });
    fireEvent.change(input, { target: { value: 'Ana' } });
    act(() => { vi.advanceTimersByTime(SEARCH_DEBOUNCE_MS - 1); });
    expect(onEvent).not.toHaveBeenCalled();
    act(() => { vi.advanceTimersByTime(1); });
    expect(onEvent).toHaveBeenCalledTimes(1);
    expect(onEvent).toHaveBeenCalledWith('c', 'change', 'Ana');
  });

  it('select mostra o valor atual entre as opções e emite change ao escolher', async () => {
    const onEvent = await exibir(w('select', { label: 'Filial', variable: 'filial', value: 'mga',
      options: [{ value: 'mga', label: 'Maringá' }, { value: 'ldb', label: 'Londrina' }] }));
    const input = screen.getByLabelText('Filial', { selector: 'input' }) as HTMLInputElement;
    expect(input.value).toBe('Maringá');
    fireEvent.click(input);
    fireEvent.click(await screen.findByRole('option', { name: 'Londrina', hidden: true }));
    expect(onEvent).toHaveBeenCalledWith('c', 'change', 'ldb');
  });
});
