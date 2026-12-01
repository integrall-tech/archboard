import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import type { SettingInfo } from '../api/tipos';
import { parseSettingValue, TenantSettings } from './ParametrosDoTenant';

const esperar = (ms = 30) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });
const base = { minimum: null, allowed: [] as string[], limit: null, limitKey: null, limitKind: null, origin: 'CATALOG' as const };

// Valores como o núcleo descreve: booleano, lista e mapa em texto JSON.
const parametros: SettingInfo[] = [
  { ...base, key: 'export.image.enabled', group: 'publicacao', type: 'BOOLEAN', defaultValue: 'true', value: 'true' },
  { ...base, key: 'data.max-rows', group: 'dados', type: 'INTEGER', defaultValue: 5000, minimum: 1, value: 5000, limit: 50000, limitKey: 'data.max-rows-ceiling', limitKind: 'CEILING' },
  { ...base, key: 'data.timeout', group: 'dados', type: 'DURATION', defaultValue: '15s', value: '10s', origin: 'TENANT', limit: '60s', limitKey: 'data.timeout-ceiling', limitKind: 'CEILING' },
  { ...base, key: 'theme.default-scheme', group: 'editor', type: 'ENUM', defaultValue: 'inherit', allowed: ['dark', 'inherit', 'light'], value: 'inherit' },
  { ...base, key: 'layout.modes-enabled', group: 'editor', type: 'LIST', defaultValue: '["grid","canvas"]', allowed: ['canvas', 'grid'], value: '["grid","canvas"]' },
  { ...base, key: 'layout.grid.breakpoints', group: 'editor', type: 'INTEGER_MAP', defaultValue: '{"lg":1200,"md":996,"sm":768,"xs":480}', value: '{"lg":1200,"md":996,"sm":768,"xs":480}' },
  { ...base, key: 'chave.nova', group: 'outro', type: 'TEXT', defaultValue: 'x', value: 'x' },
];

function servidor(recusa?: unknown) {
  const chamadas: { metodo: string; url: string; corpo?: unknown }[] = [];
  const json = (s: number, b: unknown, t = 'application/json') => new Response(JSON.stringify(b), { status: s, headers: { 'Content-Type': t } });
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, corpo });
    if (u.endsWith('/settings') && metodo === 'GET') return json(200, parametros);
    if (metodo === 'PUT') {
      if (recusa) return json(422, recusa, 'application/problem+json');
      const key = decodeURIComponent(u.split('/settings/')[1]!);
      const p = parametros.find((x) => x.key === key)!;
      const v = (corpo as { value: unknown }).value;
      return json(200, { ...p, value: typeof v === 'object' || typeof v === 'boolean' ? JSON.stringify(v) : v, origin: 'TENANT' });
    }
    return json(404, { code: 'resource.not-found' });
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

const montar = (fetch: typeof globalThis.fetch) =>
  render(<MantineProvider><ArchBoardProvider baseUrl="/api" fetch={fetch} locale="pt-BR"><TenantSettings /></ArchBoardProvider></MantineProvider>);

describe('parâmetros do tenant', () => {
  it('converte os valores em texto JSON do núcleo', () => {
    expect(parseSettingValue('BOOLEAN', 'false')).toBe(false);
    expect(parseSettingValue('LIST', '["grid"]')).toEqual(['grid']);
    expect(parseSettingValue('INTEGER_MAP', '{"lg":1}')).toEqual({ lg: 1 });
    expect(parseSettingValue('DURATION', '15s')).toBe('15s');
    expect(parseSettingValue('INTEGER', 5)).toBe(5);
  });

  it('grupos na ordem da RFC-005, rótulo, origem, padrão e limite', async () => {
    montar(servidor().fetch);
    await esperar();
    const grupos = [...screen.getByTestId('settings-groups').querySelectorAll('[data-group]')].map((g) => g.getAttribute('data-group'));
    expect(grupos).toEqual(['dados', 'editor', 'publicacao', 'outro']);
    const timeout = screen.getByTestId('setting-data.timeout');
    expect(timeout.textContent).toContain('Tempo por consulta');
    expect(timeout.textContent).toContain('Alterado pelo tenant');
    expect(timeout.textContent).toContain('padrão: 15s');
    expect(timeout.textContent).toContain('teto da instalação: 60s');
    expect(screen.getByTestId('setting-layout.modes-enabled').textContent).toContain('Modos de layout disponíveis');
    // Chave sem rótulo nos pacotes mostra a própria chave.
    expect(screen.getByTestId('setting-chave.nova').textContent).toContain('chave.nova');
    expect((within(screen.getByTestId('setting-export.image.enabled')).getByRole('switch') as HTMLInputElement).checked).toBe(true);
  });

  it('grava no formato JSON do tipo: booleano, mapa e inteiro', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    const exportar = screen.getByTestId('setting-export.image.enabled');
    fireEvent.click(within(exportar).getByRole('switch'));
    fireEvent.click(within(exportar).getByRole('button', { name: 'Salvar Exportar painel como imagem' }));
    await esperar();
    const quebras = screen.getByTestId('setting-layout.grid.breakpoints');
    fireEvent.change(within(quebras).getByLabelText('lg'), { target: { value: '1280' } });
    fireEvent.click(within(quebras).getByRole('button', { name: /^Salvar/ }));
    await esperar();
    expect(s.chamadas.filter((c) => c.metodo === 'PUT').map((c) => [c.url, c.corpo])).toEqual([
      ['/api/settings/export.image.enabled', { value: false }],
      ['/api/settings/layout.grid.breakpoints', { value: { lg: 1280, md: 996, sm: 768, xs: 480 } }],
    ]);
    expect(exportar.getAttribute('data-origin')).toBe('TENANT');
    expect(exportar.textContent).toContain('Gravado.');
  });

  it('valida antes de enviar: teto da instalação e formato de duração', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    const linhas = screen.getByTestId('setting-data.max-rows');
    fireEvent.change(within(linhas).getByRole('textbox'), { target: { value: '60000' } });
    expect(linhas.textContent).toContain('O teto da instalação é 50000.');
    expect((within(linhas).getByRole('button', { name: /^Salvar/ }) as HTMLButtonElement).disabled).toBe(true);
    const tempo = screen.getByTestId('setting-data.timeout');
    fireEvent.change(within(tempo).getByRole('textbox'), { target: { value: '10 segundos' } });
    expect(tempo.textContent).toContain('Use número e unidade');
    fireEvent.click(within(tempo).getByRole('button', { name: 'Descartar' }));
    expect((within(tempo).getByRole('textbox') as HTMLInputElement).value).toBe('10s');
    expect(s.chamadas.filter((c) => c.metodo === 'PUT')).toHaveLength(0);
  });

  it('recusa do núcleo aparece no parâmetro', async () => {
    montar(servidor({ code: 'setting.above-ceiling', status: 422, detail: 'O valor de data.max-rows não pode passar de 50000 (data.max-rows-ceiling).' }).fetch);
    await esperar();
    const linhas = screen.getByTestId('setting-data.max-rows');
    fireEvent.change(within(linhas).getByRole('textbox'), { target: { value: '100' } });
    fireEvent.click(within(linhas).getByRole('button', { name: /^Salvar/ }));
    await esperar();
    expect(within(linhas).getByTestId('save-error').textContent).toContain('não pode passar de 50000');
  });
});
