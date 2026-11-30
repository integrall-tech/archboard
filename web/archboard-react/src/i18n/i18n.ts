// Idiomas da interface (tarefa 1.5; CONSTITUTION, invariante 5). Nenhum texto fixo no código: tudo vem
// destes pacotes de mensagens, com pt-BR como padrão. O hospedeiro pode sobrescrever ou acrescentar
// mensagens por idioma.
import ptBR from './mensagens/pt-BR.json';
import enUS from './mensagens/en-US.json';
import es from './mensagens/es.json';

export type Messages = Readonly<Record<string, string>>;

/** Idiomas que o pacote traz. Outros idiomas podem vir do hospedeiro em {@link TranslatorOptions.messages}. */
export const BUNDLED_LOCALES = ['pt-BR', 'en-US', 'es'] as const;
export const DEFAULT_LOCALE = 'pt-BR';

const BUNDLES: Readonly<Record<string, Messages>> = { 'pt-BR': ptBR, 'en-US': enUS, es };

export interface TranslatorOptions {
  /** Mensagens do hospedeiro por idioma; valem sobre as do pacote. */
  messages?: Readonly<Record<string, Messages>>;
}

export type TranslationParams = Readonly<Record<string, string | number>>;

export interface Translator {
  /** Idioma pedido, como recebido (ex.: "en-US"). */
  readonly locale: string;
  t(key: string, params?: TranslationParams): string;
  has(key: string): boolean;
}

/**
 * Cadeia de idiomas para um pedido: o idioma exato, o idioma sem região, outro do pacote com a mesma
 * língua ("es-AR" acha "es"; "en-GB" acha "en-US") e, por fim, o padrão.
 */
export function localeChain(locale: string, available: readonly string[]): string[] {
  const chain: string[] = [];
  const push = (l: string | undefined) => {
    if (l && available.includes(l) && !chain.includes(l)) chain.push(l);
  };
  const language = locale.split('-')[0]?.toLowerCase();
  push(locale);
  push(language);
  for (const l of available) {
    if (l.split('-')[0]?.toLowerCase() === language) push(l);
  }
  push(DEFAULT_LOCALE);
  return chain;
}

const PLACEHOLDER = /\{(\w+)\}/g;

export function createTranslator(locale: string = DEFAULT_LOCALE, options: TranslatorOptions = {}): Translator {
  const host = options.messages ?? {};
  const available = [...new Set([...Object.keys(BUNDLES), ...Object.keys(host)])];
  const layers = localeChain(locale, available).flatMap((l) => [host[l], BUNDLES[l]]).filter(
    (m): m is Messages => m !== undefined);

  const lookup = (key: string): string | undefined => {
    for (const layer of layers) {
      const text = layer[key];
      if (text !== undefined) return text;
    }
    return undefined;
  };

  return {
    locale,
    has: (key) => lookup(key) !== undefined,
    t(key, params) {
      const text = lookup(key);
      // Chave sem mensagem aparece como a própria chave: fica visível no teste e na tela, sem quebrar.
      if (text === undefined) return key;
      if (!params) return text;
      return text.replace(PLACEHOLDER, (all, name: string) =>
        Object.prototype.hasOwnProperty.call(params, name) ? String(params[name]) : all);
    },
  };
}
