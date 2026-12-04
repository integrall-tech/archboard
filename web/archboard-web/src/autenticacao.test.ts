import { describe, expect, it, vi } from 'vitest';
import type { User } from 'oidc-client-ts';
import { criarSessao, entrar, type Sessao } from './autenticacao';

const usuario = (extra: Partial<User> = {}) => ({ access_token: 'tk', expired: false, profile: { sub: 'ana' }, state: undefined, ...extra }) as unknown as User;

function falso(atual: User | null): Sessao & { redirecionado: unknown[] } {
  const redirecionado: unknown[] = [];
  return {
    redirecionado,
    getUser: vi.fn(async () => atual),
    signinRedirect: vi.fn(async (a?: { state?: unknown }) => { redirecionado.push(a?.state); }),
    signinRedirectCallback: vi.fn(async () => usuario({ state: '#/templates' } as Partial<User>)),
    signoutRedirect: vi.fn(async () => {}),
  };
}

const local = (url: string) => new URL(url) as unknown as Location;

describe('login OIDC com PKCE (ADR-027, item 3)', () => {
  it('sem usuário, vai ao provedor guardando a rota pedida', async () => {
    const s = falso(null);
    expect(await entrar(s, local('https://bi.exemplo.com/#/datasets'), window.history)).toBeNull();
    expect(s.redirecionado).toEqual(['#/datasets']);
  });

  it('usuário vencido também vai ao provedor; válido entra direto', async () => {
    const vencido = falso(usuario({ expired: true } as Partial<User>));
    expect(await entrar(vencido, local('https://bi.exemplo.com/'), window.history)).toBeNull();
    expect(vencido.redirecionado).toEqual(['#/paineis']);
    const valido = falso(usuario());
    expect((await entrar(valido, local('https://bi.exemplo.com/'), window.history))?.access_token).toBe('tk');
  });

  it('na volta do provedor, troca o código e tira-o da barra de endereço, voltando à rota pedida', async () => {
    const s = falso(null);
    const replace = vi.fn();
    const u = await entrar(s, local('https://bi.exemplo.com/?code=abc&state=xyz'), { replaceState: replace } as unknown as History);
    expect(u?.access_token).toBe('tk');
    expect(s.signinRedirectCallback).toHaveBeenCalledWith('https://bi.exemplo.com/?code=abc&state=xyz');
    expect(replace).toHaveBeenCalledWith(null, '', '/#/templates');
  });

  it('cliente público com code e PKCE; sem emissor ou cliente, recusa', () => {
    expect(() => criarSessao({ apiBaseUrl: '/api', oidc: { issuer: null, clientId: 'web' } })).toThrow('oidc');
    const s = criarSessao({ apiBaseUrl: '/api', oidc: { issuer: 'https://login.exemplo.com/realms/x', clientId: 'archboard-web' } },
      'https://bi.exemplo.com') as unknown as { settings: { response_type: string; client_secret?: string; redirect_uri: string } };
    expect(s.settings.response_type).toBe('code');
    expect(s.settings.client_secret).toBeUndefined();
    expect(s.settings.redirect_uri).toBe('https://bi.exemplo.com/');
  });
});
