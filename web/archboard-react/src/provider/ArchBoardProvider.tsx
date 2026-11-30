// Provider do ArchBoard (tarefa 1.3): URL base, token, tema, idioma e widgets. Cada provider tem o
// próprio cliente, idioma e registro: duas instâncias na mesma página não compartilham estado.
import { createContext, useContext, useMemo, useRef, type ReactNode } from 'react';
import { useComputedColorScheme } from '@mantine/core';
import { createApiClient, type ApiClient, type TokenSource } from '../api/cliente';
import { createTranslator, DEFAULT_LOCALE, type Messages, type Translator } from '../i18n/i18n';
import { createWidgetRegistry, type AnyWidgetDefinition, type WidgetRegistry } from '../registro/registro';
import { CATALOG_WIDGETS } from '../registro/catalogo';

export interface ArchBoardProviderProps {
  /** URL base da API, com o prefixo (`archboard.api.prefix` do servidor, RFC-005). */
  baseUrl: string;
  /** Token do usuário, fixo ou obtido a cada chamada. O escopo sai dele, no servidor (ADR-007). */
  token?: TokenSource;
  /** Idioma da interface e das mensagens de erro do servidor. Padrão: pt-BR. */
  locale?: string;
  /**
   * Esquema do hospedeiro, para painéis com `theme.scheme: "inherit"`. Sem ele, segue o esquema
   * calculado do MantineProvider do hospedeiro.
   */
  colorScheme?: 'light' | 'dark';
  /**
   * Widgets do hospedeiro, somados aos do catálogo. Tipo repetido é recusado. Passe uma lista estável
   * (constante ou memorizada): lista nova a cada render recria o registro.
   */
  widgets?: readonly AnyWidgetDefinition[];
  /** Mensagens do hospedeiro por idioma, sobre as do pacote. */
  messages?: Readonly<Record<string, Messages>>;
  /** fetch alternativo (testes, interceptação pelo hospedeiro). */
  fetch?: typeof fetch;
  children?: ReactNode;
}

export interface ArchBoardContextValue {
  api: ApiClient;
  i18n: Translator;
  locale: string;
  /** Esquema do hospedeiro, já resolvido. */
  hostScheme: 'light' | 'dark';
  /** Catálogo mais os widgets do hospedeiro, só desta instância. */
  widgets: WidgetRegistry;
}

const ArchBoardContext = createContext<ArchBoardContextValue | null>(null);

const NONE: readonly never[] = Object.freeze([]);

export function ArchBoardProvider(props: ArchBoardProviderProps) {
  const { baseUrl, token, locale = DEFAULT_LOCALE, colorScheme, widgets = NONE, messages, fetch, children } = props;
  const computed = useComputedColorScheme('light');
  const hostScheme = colorScheme ?? computed;

  // O token pode mudar a cada render (função nova, token renovado) sem recriar o cliente, o que
  // dispararia nova busca de tudo.
  const tokenRef = useRef(token);
  tokenRef.current = token;

  const api = useMemo(() => createApiClient({
    baseUrl,
    locale,
    fetch,
    token: () => {
      const t = tokenRef.current;
      return typeof t === 'function' ? t() : t;
    },
  }), [baseUrl, locale, fetch]);

  const registry = useMemo(() => createWidgetRegistry(CATALOG_WIDGETS, widgets), [widgets]);

  const i18n = useMemo(() => createTranslator(locale, { messages }), [locale, messages]);

  const value = useMemo<ArchBoardContextValue>(
    () => ({ api, i18n, locale, hostScheme, widgets: registry }),
    [api, i18n, locale, hostScheme, registry],
  );
  return <ArchBoardContext.Provider value={value}>{children}</ArchBoardContext.Provider>;
}

/** Erro de programação, não de tela: o código é estável e não precisa de tradução. */
export const PROVIDER_MISSING = 'archboard.provider-missing';

export function useArchBoard(): ArchBoardContextValue {
  const ctx = useContext(ArchBoardContext);
  if (!ctx) throw new Error(PROVIDER_MISSING);
  return ctx;
}

export function useTranslator(): Translator {
  return useArchBoard().i18n;
}
