import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { comProvider, TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { DashboardWidget } from '../../modelo';
import { parseBlocks, safeHref } from './markdown';

const w = (id: string, type: string, props: Record<string, unknown>): DashboardWidget => ({ id, type, typeVersion: 1, placement: {}, props });
const exibir = async (wd: DashboardWidget, locale = 'pt-BR') => {
  render(comProvider(<WidgetFrame widget={wd} data={{ status: 'none' }} theme={TEMA} />, builtinWidgets, locale));
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
};

describe('rich-text', () => {
  it('títulos, parágrafos, listas, negrito, itálico e link https', async () => {
    await exibir(w('t', 'rich-text', { content: '# Metas\nVendas **acima** da _meta_.\n\n- Norte\n- Sul\n\n1. um\n2. dois\n\nVeja [o manual](https://exemplo.com.br/manual).' }));
    const el = screen.getByTestId('t');
    expect(el.querySelector('h3')!.textContent).toBe('Metas');
    expect(el.querySelector('strong')!.textContent).toBe('acima');
    expect(el.querySelector('em')!.textContent).toBe('meta');
    expect([...el.querySelectorAll('ul li')].map((li) => li.textContent)).toEqual(['Norte', 'Sul']);
    expect([...el.querySelectorAll('ol li')].map((li) => li.textContent)).toEqual(['um', 'dois']);
    const a = screen.getByRole('link', { name: 'o manual' });
    expect(a.getAttribute('href')).toBe('https://exemplo.com.br/manual');
    expect(a.getAttribute('rel')).toBe('noopener noreferrer');
  });

  // Cenário: Conteúdo com script.
  it('HTML e link javascript: aparecem como texto', async () => {
    await exibir(w('t', 'rich-text', { content: '<script>alert(1)</script> e [clique](javascript:alert(2)) e <img src=x onerror=alert(3)>' }));
    const el = screen.getByTestId('t');
    expect(el.querySelector('script, img')).toBeNull();
    expect(screen.queryByRole('link')).toBeNull();
    expect(el.textContent).toContain('<script>alert(1)</script>');
    expect(el.textContent).toContain('[clique](javascript:alert(2))');
  });

  it('só https vira link', () => {
    expect(safeHref('https://a.b/c')).toBe('https://a.b/c');
    for (const h of ['http://a.b', 'javascript:alert(1)', 'data:text/html,x', '//a.b', 'vbscript:x', 'mailto:a@b']) expect(safeHref(h)).toBeNull();
  });

  it('linhas seguidas formam um parágrafo; linha em branco separa', () => {
    expect(parseBlocks('a\nb\n\nc')).toEqual([{ kind: 'paragraph', text: 'a b' }, { kind: 'paragraph', text: 'c' }]);
  });
});

describe('date-time', () => {
  afterEach(() => vi.useRealTimers());
  it('data por extenso e hora no idioma do provider', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 29, 14, 5, 9));
    await exibir(w('d', 'date-time', { display: 'datetime' }));
    const el = screen.getByTestId('d');
    expect(el.textContent).toContain('14:05');
    expect(el.textContent).toContain('domingo, 29 de novembro de 2026');
    expect(el.querySelector('time')!.getAttribute('datetime')).toBe(new Date(2026, 10, 29, 14, 5, 9).toISOString());
  });

  it('só a hora, com segundos, em inglês', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 29, 14, 5, 9));
    await exibir(w('d', 'date-time', { display: 'time', seconds: true }), 'en-US');
    expect(screen.getByTestId('d').textContent).toBe('02:05:09 PM');
  });
});

describe('marquee', () => {
  afterEach(() => vi.restoreAllMocks());
  it('tem botão de pausa (WCAG 2.2.2) que alterna o estado', async () => {
    await exibir(w('m', 'marquee', { text: 'Promoção de bebidas até sexta' }));
    expect(screen.getByTestId('m').textContent).toContain('Promoção de bebidas até sexta');
    const b = screen.getByRole('button', { name: 'Pausar o letreiro' });
    fireEvent.click(b);
    expect(screen.getByRole('button', { name: 'Continuar o letreiro' }).getAttribute('aria-pressed')).toBe('true');
  });

  it('com prefers-reduced-motion, fica parado e sem botão', async () => {
    vi.spyOn(window, 'matchMedia').mockImplementation((q: string) => ({
      matches: q.includes('reduce'), media: q, onchange: null, addListener: () => {}, removeListener: () => {},
      addEventListener: () => {}, removeEventListener: () => {}, dispatchEvent: () => false,
    }) as MediaQueryList);
    await exibir(w('m', 'marquee', { text: 'Aviso' }));
    expect(screen.getByTestId('m').textContent).toBe('Aviso');
    expect(screen.queryByRole('button')).toBeNull();
  });
});
