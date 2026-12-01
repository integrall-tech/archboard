// Provider do ArchBoard (tarefa 1.3): URL base, token, tema, idioma e widgets. Cada provider tem o
// próprio cliente, idioma e registro: duas instâncias na mesma página não compartilham estado.
import { createContext, useContext, useMemo, useRef, type ReactNode } from 'react';
import { useComputedColorScheme } from '@mantine/core';
import { createApiClient, type ApiClient, type TokenSource } from '../api/cliente';
import { createTranslator, DEFAULT_LOCALE, type Messages, type Translator } from '../i18n/i18n';
import { createWidgetRegistry, type AnyWidgetDefinition, type WidgetRegistry } from '../registro/registro';
import { builtinWidgets } from '../registro/catalogo';
import type { PaletteSet } from '../tema/paletas';
import type { ArchBoardIcons } from '../icones/nomes';
import type { FieldEditor } from '../contrato/widget';

export interface ArchBoardProviderProps {
  /** URL base da API, com o prefixo (`archboard.api.prefix` do servidor, RFC-005). */
  baseUrl: string;
  /**
   * Token do usuário, fixo ou obtido a cada chamada (RFC-001, seção 6). O escopo sai dele, no servidor
   * (ADR-007).
   */
  getToken?: TokenSource;
  /** Idioma da interface e das mensagens de erro do servidor. Padrão: pt-BR. */
  locale?: string;
  /**
   * Esquema do hospedeiro, para painéis com `theme.scheme: "inherit"`. Sem ele, segue o esquema
   * calculado do MantineProvider do hospedeiro.
   */
  colorScheme?: 'light' | 'dark';
  /**
   * Widgets disponíveis (RFC-001, seção 6: `[...builtinWidgets, ...proprios]`). Sem a propriedade, os
   * do catálogo. Tipo repetido é recusado. Passe uma lista estável (constante ou memorizada): lista
   * nova a cada render recria o registro.
   */
  widgets?: readonly AnyWidgetDefinition[];
  /**
   * Paletas do tenant (`theme.palettes`, RFC-003 seção 6.1), por identificador, com cores para o
   * esquema claro e o escuro. Substituem a embutida de mesmo identificador.
   */
  palettes?: PaletteSet;
  /**
   * Recortes geográficos informados pelo hospedeiro, por identificador (`maps.geojson`, RFC-005), como
   * GeoJSON com a propriedade `codarea` em cada feição. Hoje: `br-municipios` (ADR-021).
   */
  geojson?: Readonly<Record<string, object>>;
  /**
   * Editores de campo customizado do painel direito do editor, por nome (`kind: "custom"`, `editor`).
   * Passe um objeto estável. Os do pacote (`structure-slots`, `table-columns`) valem sem registro.
   */
  fieldEditors?: Readonly<Record<string, FieldEditor>>;
  /**
   * Ícones da barra do editor trocados pelo hospedeiro, por nome (RFC-003, seção 5.1): URL de imagem ou
   * elemento React. O que não vier fica com o padrão. Passe um objeto estável.
   */
  icons?: ArchBoardIcons;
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
  /** Widgets desta instância. */
  widgets: WidgetRegistry;
  /** Paletas do tenant informadas pelo hospedeiro. */
  palettes: PaletteSet;
  /** Recortes geográficos do hospedeiro. */
  geojson: Readonly<Record<string, object>>;
  /** Editores de campo customizado do hospedeiro. */
  fieldEditors: Readonly<Record<string, FieldEditor>>;
  /** Ícones trocados pelo hospedeiro. */
  icons: ArchBoardIcons;
}

const ArchBoardContext = createContext<ArchBoardContextValue | null>(null);
const NO_GEOJSON: Readonly<Record<string, object>> = Object.freeze({});
const NO_ICONS: ArchBoardIcons = Object.freeze({});
const NO_EDITORS: Readonly<Record<string, FieldEditor>> = Object.freeze({});

export function ArchBoardProvider(props: ArchBoardProviderProps) {
  const { baseUrl, getToken, locale = DEFAULT_LOCALE, colorScheme, widgets = builtinWidgets, palettes, geojson, fieldEditors, icons, messages, fetch, children } = props;
  const computed = useComputedColorScheme('light');
  const hostScheme = colorScheme ?? computed;

  // O token pode mudar a cada render (função nova, token renovado) sem recriar o cliente, o que
  // dispararia nova busca de tudo.
  const tokenRef = useRef(getToken);
  tokenRef.current = getToken;

  const api = useMemo(() => createApiClient({
    baseUrl,
    locale,
    fetch,
    token: () => {
      const t = tokenRef.current;
      return typeof t === 'function' ? t() : t;
    },
  }), [baseUrl, locale, fetch]);

  const registry = useMemo(() => createWidgetRegistry(widgets), [widgets]);

  const i18n = useMemo(() => createTranslator(locale, { messages }), [locale, messages]);

  // Objeto novo com as mesmas cores não deve refazer o tema dos widgets.
  const palettesKey = JSON.stringify(palettes ?? {});
  const stablePalettes = useMemo<PaletteSet>(() => JSON.parse(palettesKey), [palettesKey]);

  const value = useMemo<ArchBoardContextValue>(
    () => ({ api, i18n, locale, hostScheme, widgets: registry, palettes: stablePalettes, geojson: geojson ?? NO_GEOJSON,
      fieldEditors: fieldEditors ?? NO_EDITORS, icons: icons ?? NO_ICONS }),
    [api, i18n, locale, hostScheme, registry, stablePalettes, geojson, fieldEditors, icons],
  );
  return <ArchBoardContext.Provider value={value}>{children}</ArchBoardContext.Provider>;
}

/**
 * Mesmo contexto com outro cliente da API, para uma parte da árvore (exibição por link, ADR-024). Interno
 * ao pacote: o hospedeiro configura o cliente só pelo provider.
 */
export function ComOutroCliente({ api, children }: { api: ApiClient; children?: ReactNode }) {
  const ctx = useArchBoard();
  const value = useMemo(() => ({ ...ctx, api }), [ctx, api]);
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
