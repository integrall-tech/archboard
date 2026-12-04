// Textos da aplicação nos três idiomas (CLAUDE.md: nenhum texto fixo no código); somam-se aos do pacote React.
import ptBR from './mensagens/pt-BR.json';
import enUS from './mensagens/en-US.json';
import es from './mensagens/es.json';

export const MENSAGENS: Readonly<Record<string, Record<string, string>>> = { 'pt-BR': ptBR, 'en-US': enUS, es };

/** O idioma do navegador entre os três; sem correspondência, pt-BR. */
export function idiomaDoNavegador(langs: readonly string[] = navigator.languages ?? [navigator.language]): string {
  for (const l of langs) {
    if (l in MENSAGENS) return l;
    const base = l.split('-')[0];
    if (base === 'pt') return 'pt-BR';
    if (base === 'en') return 'en-US';
    if (base === 'es') return 'es';
  }
  return 'pt-BR';
}
