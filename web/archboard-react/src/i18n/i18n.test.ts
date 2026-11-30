import { describe, expect, it } from 'vitest';
import { createTranslator, localeChain, BUNDLED_LOCALES } from './i18n';
import ptBR from './mensagens/pt-BR.json';
import enUS from './mensagens/en-US.json';
import es from './mensagens/es.json';

const bundles: Record<string, Record<string, string>> = { 'pt-BR': ptBR, 'en-US': enUS, es };
const placeholders = (s: string) => [...s.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();

describe('pacotes de idioma (tarefa 1.5)', () => {
  it('os três idiomas têm as mesmas chaves, sem texto vazio', () => {
    const chaves = Object.keys(ptBR).sort();
    for (const l of BUNDLED_LOCALES) {
      expect(Object.keys(bundles[l]!).sort(), l).toEqual(chaves);
      for (const [k, v] of Object.entries(bundles[l]!)) expect(v.trim(), `${l} ${k}`).not.toBe('');
    }
  });

  it('cada mensagem tem os mesmos marcadores nos três idiomas', () => {
    for (const k of Object.keys(ptBR)) {
      const esperado = placeholders(bundles['pt-BR']![k]!);
      for (const l of BUNDLED_LOCALES) expect(placeholders(bundles[l]![k]!), `${l} ${k}`).toEqual(esperado);
    }
  });
});

describe('createTranslator', () => {
  it('traduz e preenche os marcadores', () => {
    expect(createTranslator('pt-BR').t('erro.http', { status: 502 })).toBe('O servidor respondeu com o status 502.');
    expect(createTranslator('en-US').t('erro.http', { status: 502 })).toBe('The server responded with status 502.');
    expect(createTranslator('es').t('erro.http', { status: 502 })).toBe('El servidor respondió con el estado 502.');
  });

  it('acha o idioma pela língua e cai no padrão', () => {
    expect(localeChain('es-AR', ['pt-BR', 'en-US', 'es'])).toEqual(['es', 'pt-BR']);
    expect(localeChain('en-GB', ['pt-BR', 'en-US', 'es'])).toEqual(['en-US', 'pt-BR']);
    expect(localeChain('fr-FR', ['pt-BR', 'en-US', 'es'])).toEqual(['pt-BR']);
    expect(createTranslator('fr-FR').t('erro.rede')).toBe(ptBR['erro.rede']);
  });

  it('mensagens do hospedeiro valem sobre as do pacote e podem trazer outro idioma', () => {
    const t = createTranslator('fr', { messages: { fr: { 'erro.rede': 'Serveur injoignable.' }, 'pt-BR': { 'meu.widget': 'Meu' } } });
    expect(t.t('erro.rede')).toBe('Serveur injoignable.');
    expect(t.t('meu.widget')).toBe('Meu');
    expect(t.t('erro.desconhecido')).toBe(ptBR['erro.desconhecido']);
  });

  it('chave sem mensagem aparece como a própria chave; marcador sem valor fica como está', () => {
    const t = createTranslator('pt-BR');
    expect(t.has('nao.existe')).toBe(false);
    expect(t.t('nao.existe')).toBe('nao.existe');
    expect(t.t('erro.http', {})).toBe('O servidor respondeu com o status {status}.');
  });
});
