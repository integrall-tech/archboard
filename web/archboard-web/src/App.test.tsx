import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import type { User } from 'oidc-client-ts';
import { App } from './App';
import type { Sessao } from './autenticacao';

const espera = async () => { await act(async () => { await new Promise((r) => setTimeout(r, 0)); }); };
const cfg = { apiBaseUrl: '/api/archboard/v1', oidc: { issuer: 'https://login.exemplo.com', clientId: 'archboard-web' } };
const usuario = { access_token: 'token-da-ana', expired: false, profile: { sub: 'ana', name: 'Ana Souza' } } as unknown as User;
const sessao = (): Sessao => ({
  getUser: async () => usuario, signinRedirect: async () => {}, signinRedirectCallback: async () => usuario, signoutRedirect: vi.fn(async () => {}),
});

describe('aplicação web do modo serviço', () => {
  afterEach(() => { vi.unstubAllGlobals(); window.location.hash = ''; });

  it('depois do login, mostra o menu e a lista de painéis, chamando a API com o token', async () => {
    const pedidos: { url: string; auth: string | null }[] = [];
    vi.stubGlobal('fetch', vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
      pedidos.push({ url: String(url), auth: new Headers(init?.headers).get('Authorization') });
      return new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
    }));
    render(<MantineProvider><App carregar={async () => cfg} sessao={sessao} locale="pt-BR" /></MantineProvider>);
    await espera();
    await espera();
    expect(screen.getByTestId('app-user').textContent).toBe('Ana Souza');
    expect(screen.getByRole('link', { name: 'Painéis' }).getAttribute('aria-current')).toBe('page');
    expect(screen.getByRole('link', { name: 'Templates e pacotes' }).getAttribute('href')).toBe('#/templates');
    expect(document.querySelector('[data-screen="dashboards-list"]')).not.toBeNull();
    const lista = pedidos.find((p) => p.url.endsWith('/dashboards'))!;
    expect(lista.url).toBe('/api/archboard/v1/dashboards');
    expect(lista.auth).toBe('Bearer token-da-ana');
  });

  it('sem OIDC configurado, mostra o aviso no idioma pedido', async () => {
    render(<MantineProvider><App carregar={async () => ({ ...cfg, oidc: { issuer: null, clientId: null } })} locale="en-US" /></MantineProvider>);
    await espera();
    expect(screen.getByRole('alert').textContent).toContain('Login is not configured');
  });

  it('sem configuração do servidor, aviso de erro', async () => {
    render(<MantineProvider><App carregar={async () => { throw new Error('x'); }} sessao={sessao} locale="es" /></MantineProvider>);
    await espera();
    expect(screen.getByRole('alert').textContent).toBe('No se pudo leer la configuración del servidor.');
  });
});
