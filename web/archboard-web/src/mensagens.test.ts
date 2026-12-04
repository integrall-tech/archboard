import { describe, expect, it } from 'vitest';
import { MENSAGENS, idiomaDoNavegador } from './mensagens';

describe('mensagens da aplicação', () => {
  it('as mesmas chaves nos três idiomas', () => {
    const chaves = Object.keys(MENSAGENS['pt-BR']!).sort();
    expect(Object.keys(MENSAGENS['en-US']!).sort()).toEqual(chaves);
    expect(Object.keys(MENSAGENS.es!).sort()).toEqual(chaves);
  });

  it('idioma do navegador', () => {
    expect(idiomaDoNavegador(['en-GB'])).toBe('en-US');
    expect(idiomaDoNavegador(['es-AR'])).toBe('es');
    expect(idiomaDoNavegador(['pt-PT'])).toBe('pt-BR');
    expect(idiomaDoNavegador(['fr-FR'])).toBe('pt-BR');
  });
});
