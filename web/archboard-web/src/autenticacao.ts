// Login OIDC com PKCE no navegador (ADR-027, item 3), pelo oidc-client-ts. O servidor não guarda senha nem sessão:
// o token vai em Authorization a cada chamada, e a renovação fica com a biblioteca (renovação silenciosa).
import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';

export interface ConfiguracaoDoServidor {
  apiBaseUrl: string;
  oidc: { issuer: string | null; clientId: string | null };
}

export async function carregarConfiguracao(fetcher: typeof fetch = fetch): Promise<ConfiguracaoDoServidor> {
  const r = await fetcher('/config.json', { headers: { Accept: 'application/json' } });
  if (!r.ok) throw new Error(`config.json: ${r.status}`);
  return (await r.json()) as ConfiguracaoDoServidor;
}

/** O que a aplicação usa do gerenciador de sessão (o UserManager do oidc-client-ts, ou um falso nos testes). */
export interface Sessao {
  getUser(): Promise<User | null>;
  signinRedirect(args?: { state?: unknown }): Promise<void>;
  signinRedirectCallback(url?: string): Promise<User>;
  signoutRedirect(): Promise<void>;
}

export function criarSessao(cfg: ConfiguracaoDoServidor, origem: string = window.location.origin): Sessao {
  if (!cfg.oidc.issuer || !cfg.oidc.clientId) throw new Error('oidc');
  return new UserManager({
    authority: cfg.oidc.issuer,
    client_id: cfg.oidc.clientId,
    redirect_uri: `${origem}/`,
    post_logout_redirect_uri: `${origem}/`,
    response_type: 'code',
    scope: 'openid profile',
    automaticSilentRenew: true,
    // Na aba e não no localStorage: fecha com a aba.
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  });
}

/**
 * Entra: volta do provedor (código na query), usuário já na sessão ou ida ao provedor. Devolve o usuário, ou
 * `null` quando o navegador foi mandado ao provedor. A rota pedida (fragmento) volta depois do login.
 */
export async function entrar(sessao: Sessao, local: Location = window.location, historico: History = window.history): Promise<User | null> {
  const q = new URLSearchParams(local.search);
  if (q.has('code') && q.has('state')) {
    const u = await sessao.signinRedirectCallback(local.href);
    const destino = typeof u.state === 'string' && u.state.startsWith('#') ? u.state : '';
    // Tira o código da barra de endereço.
    historico.replaceState(null, '', `${local.pathname}${destino}`);
    return u;
  }
  const atual = await sessao.getUser();
  if (atual && !atual.expired) return atual;
  await sessao.signinRedirect({ state: local.hash || '#/paineis' });
  return null;
}
