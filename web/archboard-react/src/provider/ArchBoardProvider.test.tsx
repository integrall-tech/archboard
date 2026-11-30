import { describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { useEffect, useState } from 'react';
import { ArchBoardProvider, useArchBoard, PROVIDER_MISSING } from './ArchBoardProvider';
import { builtinWidgets } from '../registro/catalogo';

function Sonda({ id }: { id: string }) {
  const { i18n, hostScheme, locale, api, widgets } = useArchBoard();
  const [status, setStatus] = useState('…');
  useEffect(() => {
    api.getRelease('r1').then(() => setStatus('ok'), (e) => setStatus(e.code));
  }, [api]);
  return <div data-testid={id}>{[locale, hostScheme, i18n.t('erro.http', { status: 1 }), widgets.list().length, status].join('|')}</div>;
}

const ok = () => new Response('{"id":"r1"}', { status: 200, headers: { 'Content-Type': 'application/json' } });

describe('ArchBoardProvider (tarefa 1.3)', () => {
  it('cada provider tem o próprio cliente, idioma, tema e widgets', async () => {
    const fa = vi.fn(async () => ok());
    const fb = vi.fn(async () => new Response('{"code":"resource.not-found","status":404}', { status: 404, headers: { 'Content-Type': 'application/problem+json' } }));
    render(
      <MantineProvider forceColorScheme="dark">
        <ArchBoardProvider baseUrl="/a" getToken="ta" fetch={fa as unknown as typeof fetch}>
          <Sonda id="a" />
        </ArchBoardProvider>
        <ArchBoardProvider baseUrl="/b" getToken={() => 'tb'} locale="es" colorScheme="light" fetch={fb as unknown as typeof fetch}
          widgets={[{ type: 'meu', typeVersion: 1, platforms: ['web'], render: () => null } as never]}>
          <Sonda id="b" />
        </ArchBoardProvider>
      </MantineProvider>,
    );
    await waitFor(() => expect(screen.getByTestId('a').textContent).toMatch(/ok$/));
    await waitFor(() => expect(screen.getByTestId('b').textContent).toMatch(/resource.not-found$/));
    // Sem a propriedade widgets, o catálogo.
    expect(screen.getByTestId('a').textContent).toBe(`pt-BR|dark|O servidor respondeu com o status 1.|${builtinWidgets.length}|ok`);
    expect(screen.getByTestId('b').textContent).toBe('es|light|El servidor respondió con el estado 1.|1|resource.not-found');
    expect((fa.mock.calls[0] as unknown[])[0]).toBe('/a/releases/r1');
    expect(((fa.mock.calls[0] as unknown[])[1] as RequestInit).headers).toMatchObject({ Authorization: 'Bearer ta' });
    expect(((fb.mock.calls[0] as unknown[])[1] as RequestInit).headers).toMatchObject({ Authorization: 'Bearer tb' });
  });

  it('trocar o token não recria o cliente nem refaz as buscas', async () => {
    const f = vi.fn(async () => ok());
    const ui = (token: string) => (
      <MantineProvider>
        <ArchBoardProvider baseUrl="/a" getToken={token} fetch={f as unknown as typeof fetch}><Sonda id="a" /></ArchBoardProvider>
      </MantineProvider>
    );
    const { rerender } = render(ui('t1'));
    await waitFor(() => expect(f).toHaveBeenCalledTimes(1));
    rerender(ui('t2'));
    await new Promise((r) => setTimeout(r, 20));
    expect(f).toHaveBeenCalledTimes(1);
  });

  it('sem provider, falha com código estável', () => {
    const erro = vi.spyOn(console, 'error').mockImplementation(() => {});
    expect(() => render(<MantineProvider><Sonda id="x" /></MantineProvider>)).toThrow(PROVIDER_MISSING);
    erro.mockRestore();
  });
});
