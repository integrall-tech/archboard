import { describe, expect, it } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { DashboardWidget } from '../../modelo';
import { BUILTIN_FIELD_EDITORS } from '../../editor/formulario/editores';
import { semMoldura } from '../../visualizador/estilo';

// O widget desenha depois de medido (ResizeObserver do teste, assíncrono).
const exibir = async (type: string, props: Record<string, unknown>) => {
  const w = { id: 't', type, typeVersion: 1, placement: {}, props } as unknown as DashboardWidget;
  const r = render(comProvider(<WidgetFrame widget={w} data={{ status: 'none' }} theme={TEMA} />, builtinWidgets, 'pt-BR'));
  await act(async () => { await new Promise((ok) => setTimeout(ok, 10)); });
  return r;
};

describe('widgets de telão', () => {
  it('estão no catálogo, na categoria Telão, sem dados', () => {
    const tipos = builtinWidgets.filter((d) => d.category === 'screen').map((d) => d.type);
    expect(tipos).toEqual(['panel-title', 'frame', 'backdrop']);
    expect(builtinWidgets.filter((d) => d.category === 'screen').every((d) => !d.dataContract)).toBe(true);
    expect(['backdrop', 'frame', 'panel-title', 'group'].every(semMoldura)).toBe(true);
    expect(semMoldura('kpi-card')).toBe(false);
  });

  it('panel-title: título, subtítulo e relógio', async () => {
    await exibir('panel-title', { title: 'Vendas ao vivo', subtitle: 'Novembro', clock: true });
    expect(screen.getByRole('heading', { name: 'Vendas ao vivo' })).toBeTruthy();
    expect(screen.getByText('Novembro')).toBeTruthy();
    expect(document.querySelector('time')!.textContent).toMatch(/^\d{2}:\d{2}$/);
  });

  // Cenário: Fundo em gradiente.
  it('backdrop: gradiente linear e opacidade', async () => {
    const { container } = await exibir('backdrop', { fill: { type: 'linear', angle: 135, stops: ['#0b1d2a', '#081318'] }, opacity: 0.5 });
    const fundo = container.querySelector('[aria-hidden="true"]') as HTMLElement;
    expect(fundo.style.background).toContain('linear-gradient(135deg');
    expect(fundo.style.opacity).toBe('0.5');
  });

  it('frame: borda e título', async () => {
    const { container } = await exibir('frame', { title: 'Equipe Norte', borderColor: '#1c7ed6', borderWidth: 3, radius: 8 });
    expect(screen.getByText('Equipe Norte')).toBeTruthy();
    const caixa = [...container.querySelectorAll('div')].find((d) => d.style.borderRadius === '8px')!;
    expect(caixa.style.border).toContain('3px solid');
  });

  it('editor de preenchimento: cor sólida e gradiente com ângulo', async () => {
    const Editor = BUILTIN_FIELD_EDITORS.fill!;
    const valores: unknown[] = [];
    render(comProvider(<Editor value="#081318" onChange={(v) => valores.push(v)} field={{ path: 'fill', label: 'x', kind: 'custom', editor: 'fill' }} widget={{ type: 'backdrop', props: {} }} />, builtinWidgets, 'pt-BR'));
    fireEvent.click(screen.getByText('Gradiente'));
    await act(async () => {});
    expect(valores.at(-1)).toEqual({ type: 'linear', angle: 135, stops: ['#081318', '#081318'] });
  });
});
