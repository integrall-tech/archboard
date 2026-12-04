import { describe, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../../provider/ArchBoardProvider';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import { TEMA } from '../../../test/apoio';
import type { DashboardWidget } from '../../modelo';
import { iframeAllowed, iframeOrigin } from './Iframe';
import { problemsFromViolations } from '../../editor/validacao';

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };

function montar(widgets: DashboardWidget[], origens: string[]) {
  const pedidos: string[] = [];
  const fetch = (async (url: RequestInfo | URL) => {
    pedidos.push(String(url));
    return new Response(JSON.stringify({ 'widgets.iframe-allowed-origins': origens }), { status: 200, headers: { 'Content-Type': 'application/json' } });
  }) as typeof globalThis.fetch;
  render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" locale="pt-BR" widgets={builtinWidgets} fetch={fetch}>
        {widgets.map((w) => <WidgetFrame key={w.id} widget={w} data={{ status: 'none' }} theme={TEMA} />)}
      </ArchBoardProvider>
    </MantineProvider>,
  );
  return pedidos;
}

const w = (id: string, props: Record<string, unknown>): DashboardWidget => ({ id, type: 'iframe', typeVersion: 1, placement: {}, props });

describe('widget iframe (RFC-003, seção 4)', () => {
  it('origem: só https, sem usuário, comparação exata de host e porta', () => {
    expect(iframeOrigin('https://Relatorios.Exemplo.com:443/x?y')).toBe('https://relatorios.exemplo.com');
    expect(iframeOrigin('http://exemplo.com')).toBeNull();
    expect(iframeOrigin('javascript:alert(1)')).toBeNull();
    expect(iframeOrigin('https://u:s@exemplo.com')).toBeNull();
    expect(iframeAllowed('https://exemplo.com.evil.com/', ['https://exemplo.com'])).toBe(false);
    expect(iframeAllowed('https://exemplo.com:8443/', ['https://exemplo.com'])).toBe(false);
    expect(iframeAllowed('https://exemplo.com/a', ['https://exemplo.com/'])).toBe(true);
  });

  it('origem permitida abre com sandbox, sem allow-same-origin; uma busca de parâmetros para todos', async () => {
    const pedidos = montar([
      w('a', { url: 'https://relatorios.exemplo.com/painel', label: 'Relatório de metas' }),
      w('b', { url: 'https://relatorios.exemplo.com/outro', allowScripts: true }),
    ], ['https://relatorios.exemplo.com']);
    await espera();
    const a = screen.getByTitle('Relatório de metas');
    expect(a.tagName).toBe('IFRAME');
    expect(a.getAttribute('sandbox')).toBe('');
    expect(a.getAttribute('referrerpolicy')).toBe('no-referrer');
    const b = screen.getByTitle('Conteúdo incorporado');
    expect(b.getAttribute('sandbox')).toBe('allow-scripts');
    for (const f of document.querySelectorAll('iframe')) expect(f.getAttribute('sandbox')).not.toContain('allow-same-origin');
    expect(pedidos).toEqual(['/api/settings/viewer']);
  });

  // Spec packaging, cenário "Origem fora da lista": painel antigo mostra o widget bloqueado.
  it('origem fora da lista ou http: bloqueado, sem iframe; sem url, mensagem', async () => {
    montar([w('a', { url: 'https://outro.exemplo.com/x' }), w('b', {})], ['https://relatorios.exemplo.com']);
    await espera();
    expect(document.querySelector('iframe')).toBeNull();
    expect(screen.getByRole('alert').textContent).toContain('https://outro.exemplo.com');
    expect(screen.getByText('Informe o endereço da página')).toBeTruthy();
  });

  it('violação do núcleo vira a mensagem própria no editor', () => {
    const doc = { schemaVersion: 1, name: 'p', layout: { mode: 'grid' }, widgets: [w('a', { url: 'http://x' })] } as never;
    expect(problemsFromViolations(doc, [{ path: '$.widgets[0].props.url', code: 'widget.iframe.origin', value: 'http://x' }]))
      .toEqual([{ key: 'validacao.iframe-origem', params: { code: 'widget.iframe.origin', path: '$.widgets[0].props.url', value: 'http://x' }, widgetId: 'a' }]);
  });
});
