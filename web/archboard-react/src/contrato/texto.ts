import type { Translator } from '../i18n/i18n';
import { localeChain } from '../i18n/i18n';
import type { I18nText } from './widget';

/** Texto de widget para a pessoa: chave de mensagem ou textos por idioma (RFC-003). */
export function resolveText(text: I18nText, i18n: Translator): string {
  if (typeof text === 'string') return i18n.t(text);
  const [locale] = localeChain(i18n.locale, Object.keys(text));
  return (locale && text[locale]) ?? Object.values(text)[0] ?? '';
}
