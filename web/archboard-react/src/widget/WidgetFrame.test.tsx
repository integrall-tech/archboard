import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { WidgetFrame, widgetProps } from './WidgetFrame';
import { comProvider, definicao, TEMA } from '../../test/apoio';
import type { WidgetData, WidgetRenderProps } from '../contrato/widget';
import type { DashboardWidget } from '../modelo';

const w = (id: string, type: string, extra: Partial<DashboardWidget> = {}): DashboardWidget =>
  ({ id, type, typeVersion: 1, placement: { lg: { x: 0, y: 0, w: 6, h: 6 } }, ...extra });

const pronto = (rows: Record<string, unknown>[]): WidgetData =>
  ({ status: 'ready', fields: [{ field: 'v' }], rows, updatedAt: '2026-11-29T00:00:00Z' });

const recebido: WidgetRenderProps<{ titulo: string; cor: string }>[] = [];
const eco = definicao<{ titulo: string; cor: string }>('eco', (p) => {
  recebido.push(p);
  return <span data-testid="eco">{p.props.titulo}|{p.props.cor}|{p.data.rows?.length}|{p.size.width}x{p.size.height}|{p.mode}|{p.theme.scheme}</span>;
}, { defaultProps: { titulo: 'padrão', cor: 'azul' } });

const estado = (id: string) => screen.getByTestId(`widget-${id}`).getAttribute('data-state');
const esperar = () => act(async () => { await new Promise((r) => setTimeout(r, 30)); });

describe('invólucro de widget (tarefa 2.3)', () => {
  it('entrega props com padrões, dados, tamanho, tema e modo ao widget pronto', async () => {
    render(comProvider(<WidgetFrame widget={w('w1', 'eco', { props: { titulo: 'Faturamento' } })} data={pronto([{ v: 1 }, { v: 2 }])} theme={TEMA} />, [eco]));
    await esperar();
    expect(estado('w1')).toBe('ready');
    expect(screen.getByTestId('eco').textContent).toBe('Faturamento|azul|2|320x200|view|light');
  });

  it('mostra carregamento e vazio sem chamar o widget', async () => {
    recebido.length = 0;
    const { rerender } = render(comProvider(<WidgetFrame widget={w('w1', 'eco')} data={{ status: 'loading' }} theme={TEMA} />, [eco]));
    await esperar();
    expect(estado('w1')).toBe('loading');
    expect(screen.getByTestId('widget-w1').getAttribute('aria-busy')).toBe('true');
    expect(screen.getByLabelText('Carregando dados')).toBeTruthy();
    rerender(comProvider(<WidgetFrame widget={w('w1', 'eco')} data={{ status: 'empty', fields: [], rows: [], updatedAt: 'x' }} theme={TEMA} />, [eco]));
    expect(estado('w1')).toBe('empty');
    expect(screen.getByText('Sem dados para exibir.')).toBeTruthy();
    expect(recebido).toHaveLength(0);
  });

  // Cenário: Falha em um dataset.
  it('erro de dados aparece só no widget, com mensagem e opção de tentar de novo', async () => {
    const retry = vi.fn();
    render(comProvider(<>
      <WidgetFrame widget={w('w1', 'eco')} data={{ status: 'error', error: { code: 'data.timeout', message: 'Tempo esgotado.' } }} theme={TEMA} onRetry={retry} />
      <WidgetFrame widget={w('w2', 'eco')} data={pronto([{ v: 1 }])} theme={TEMA} />
    </>, [eco]));
    await esperar();
    expect(estado('w1')).toBe('error');
    expect(estado('w2')).toBe('ready');
    expect(screen.getByRole('alert').textContent).toContain('Tempo esgotado.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(retry).toHaveBeenCalledTimes(1);
  });

  it('falha de renderização fica no limite do widget; tentar de novo remonta', async () => {
    const erro = vi.spyOn(console, 'error').mockImplementation(() => {});
    let quebrar = true;
    const fragil = definicao('fragil', () => { if (quebrar) throw new Error('bug'); return <span>recuperado</span>; });
    const onRenderError = vi.fn();
    render(comProvider(<>
      <WidgetFrame widget={w('w1', 'fragil')} data={pronto([{ v: 1 }])} theme={TEMA} onRenderError={onRenderError} />
      <WidgetFrame widget={w('w2', 'eco')} data={pronto([{ v: 1 }])} theme={TEMA} />
    </>, [eco, fragil]));
    await esperar();
    expect(screen.getByText('Este widget não pôde ser exibido.')).toBeTruthy();
    expect(screen.getByTestId('eco')).toBeTruthy();
    expect(onRenderError).toHaveBeenCalledWith('w1', expect.any(Error));
    quebrar = false;
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await esperar();
    expect(screen.getByText('recuperado')).toBeTruthy();
    erro.mockRestore();
  });

  // Cenário: Tipo não registrado.
  it('tipo não registrado vira aviso no lugar do widget, e os demais aparecem', async () => {
    render(comProvider(<>
      <WidgetFrame widget={w('w1', 'mapa-3d')} data={pronto([])} theme={TEMA} />
      <WidgetFrame widget={w('w2', 'eco')} data={pronto([{ v: 1 }])} theme={TEMA} />
    </>, [eco]));
    await esperar();
    expect(estado('w1')).toBe('unknown-type');
    expect(screen.getByTestId('widget-w1').textContent).toBe('O tipo de widget mapa-3d não está disponível nesta aplicação.');
    expect(estado('w2')).toBe('ready');
  });

  // Cenário: Widget de terceiro.
  it('widget do hospedeiro é exibido como um do catálogo, e emite eventos com o id', async () => {
    const onEvent = vi.fn();
    const rota = definicao('vendax.rota', ({ emit, data }) => <button onClick={() => emit('click', { linhas: data.rows?.length })}>rota</button>);
    render(comProvider(<WidgetFrame widget={w('w9', 'vendax.rota')} data={pronto([{ v: 1 }])} theme={TEMA} onEvent={onEvent} />, [rota]));
    await esperar();
    fireEvent.click(screen.getByRole('button', { name: 'rota' }));
    expect(onEvent).toHaveBeenCalledWith('w9', 'click', { linhas: 1 });
  });

  it('migra props de versão antiga e recusa versão mais nova que a registrada', async () => {
    const v2 = definicao('kpi-x', ({ props }) => <span data-testid="kpi">{String(props.rotulo)}</span>, {
      typeVersion: 2, defaultProps: { rotulo: '' },
      migrate: (p) => ({ rotulo: (p as { title?: string }).title ?? '' }),
    });
    expect(widgetProps(v2, w('a', 'kpi-x', { props: { title: 'Antigo' } }))).toEqual({ rotulo: 'Antigo' });
    render(comProvider(<>
      <WidgetFrame widget={w('w1', 'kpi-x', { props: { title: 'Antigo' } })} data={pronto([{ v: 1 }])} theme={TEMA} />
      <WidgetFrame widget={w('w2', 'kpi-x', { typeVersion: 3 })} data={pronto([{ v: 1 }])} theme={TEMA} />
    </>, [v2]));
    await esperar();
    expect(screen.getByTestId('kpi').textContent).toBe('Antigo');
    expect(estado('w2')).toBe('unsupported-version');
  });

  it('textos do invólucro seguem o idioma do provider', async () => {
    render(comProvider(<WidgetFrame widget={w('w1', 'nada')} data={pronto([])} theme={TEMA} />, [], 'es'));
    await esperar();
    expect(screen.getByTestId('widget-w1').textContent).toBe('El tipo de widget nada no está disponible en esta aplicación.');
  });

  it('dados novos limpam uma falha de renderização anterior', async () => {
    const erro = vi.spyOn(console, 'error').mockImplementation(() => {});
    const depende = definicao('depende', ({ data }) => { if (data.rows?.length === 0) throw new Error('vazio'); return <span>ok</span>; });
    function Casca() {
      const [d, setD] = useState<WidgetData>({ status: 'ready', fields: [], rows: [] as never, updatedAt: 't1' });
      return <>
        <button onClick={() => setD(pronto([{ v: 1 }]))}>novos</button>
        <WidgetFrame widget={w('w1', 'depende')} data={d} theme={TEMA} />
      </>;
    }
    render(comProvider(<Casca />, [depende]));
    await esperar();
    expect(screen.getByText('Este widget não pôde ser exibido.')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'novos' }));
    await esperar();
    expect(screen.getByText('ok')).toBeTruthy();
    erro.mockRestore();
  });
});
