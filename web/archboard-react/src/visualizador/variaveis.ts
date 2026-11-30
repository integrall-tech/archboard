// Variáveis globais e parâmetros {{chave}} (tarefa 3.2; RFC-003, seção 2; RFC-004, seção 1.1).
//
// - Um valor que é só "{{chave}}" vira o valor da variável, com o tipo dela (objeto de período,
//   número, lista). Sem valor, o parâmetro não vai na chamada, e o servidor aplica o "obrigatório".
// - "{{chave}}" no meio de um texto é substituído pelo texto do valor; sem valor, por nada.
// - Objetos e listas são percorridos.
import type { DashboardVariable } from '../modelo';

export type VariableValues = Readonly<Record<string, unknown>>;

const WHOLE = /^\{\{\s*([A-Za-z_][A-Za-z0-9_.]*)\s*\}\}$/;
const EMBEDDED = /\{\{\s*([A-Za-z_][A-Za-z0-9_.]*)\s*\}\}/g;

/** Marca de "sem valor": o parâmetro sai da chamada. */
const OMIT = Symbol('omit');

function lookup(values: VariableValues, key: string): unknown {
  if (Object.prototype.hasOwnProperty.call(values, key)) return values[key];
  // Caminho: {{periodo.inicio}}.
  let current: unknown = values;
  for (const part of key.split('.')) {
    if (current === null || typeof current !== 'object' || !Object.prototype.hasOwnProperty.call(current, part)) return undefined;
    current = (current as Record<string, unknown>)[part];
  }
  return current;
}

function asText(v: unknown): string {
  if (v === undefined || v === null) return '';
  if (typeof v === 'object') return JSON.stringify(v);
  return String(v);
}

/** Texto com {{chave}} preenchido (títulos, conteúdo). */
export function interpolate(text: string, values: VariableValues): string {
  return text.replace(EMBEDDED, (_, key: string) => asText(lookup(values, key)));
}

function resolve(value: unknown, values: VariableValues): unknown {
  if (typeof value === 'string') {
    const whole = WHOLE.exec(value);
    if (whole) {
      const v = lookup(values, whole[1]!);
      return v === undefined || v === null ? OMIT : v;
    }
    return value.includes('{{') ? interpolate(value, values) : value;
  }
  if (Array.isArray(value)) {
    return value.map((v) => resolve(v, values)).filter((v) => v !== OMIT);
  }
  if (value !== null && typeof value === 'object') {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value)) {
      const r = resolve(v, values);
      if (r !== OMIT) out[k] = r;
    }
    return out;
  }
  return value;
}

/** Parâmetros do widget com as variáveis resolvidas. */
export function resolveParams(params: Readonly<Record<string, unknown>> | undefined, values: VariableValues): Record<string, unknown> {
  if (!params) return {};
  return resolve(params, values) as Record<string, unknown>;
}

/**
 * Valores iniciais: o padrão de cada variável do painel e, por cima, os do hospedeiro (propriedade
 * `variables` do visualizador). Valor do hospedeiro para chave que o painel não declara também vale:
 * o painel pode usá-la em {{chave}}.
 */
export function initialValues(variables: readonly DashboardVariable[] | undefined, host: VariableValues | undefined): Record<string, unknown> {
  const values: Record<string, unknown> = {};
  for (const v of variables ?? []) {
    if (v.default !== undefined && v.default !== null) values[v.key] = v.default;
  }
  return { ...values, ...(host ?? {}) };
}
