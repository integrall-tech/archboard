// Variáveis globais e parâmetros {{chave}} (tarefa 3.2; RFC-003, seção 2; RFC-004, seção 1.1).
//
// - Um valor que é só "{{chave}}" vira o valor da variável, com o tipo dela (objeto de período,
//   número, lista). Sem valor, o parâmetro não vai na chamada, e o servidor aplica o "obrigatório".
// - "{{chave}}" no meio de um texto é substituído pelo texto do valor; sem valor, por nada.
// - Objetos e listas são percorridos.
import type { DashboardVariable } from '../modelo';
import { toDate, toDateRange } from './periodo';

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

/** Prefixo dos parâmetros de URL das variáveis com `source: "url"` (RFC-004, seção 1.1). */
export const URL_PREFIX = 'v.';

/** Valor convertido pelo tipo da variável; `undefined` quando não se encaixa. */
export function normalizeValue(variable: DashboardVariable | undefined, value: unknown, now: Date): unknown {
  if (value === undefined || value === null) return undefined;
  switch (variable?.type) {
    case 'dateRange': return toDateRange(value, now);
    case 'date': return toDate(value, now);
    case 'number': {
      const n = typeof value === 'number' ? value : typeof value === 'string' && value.trim() !== '' ? Number(value) : NaN;
      return Number.isFinite(n) ? n : undefined;
    }
    case 'boolean':
      if (typeof value === 'boolean') return value;
      return value === 'true' ? true : value === 'false' ? false : undefined;
    case 'list': return Array.isArray(value) ? value : [value];
    case 'string': return typeof value === 'string' ? value : String(value);
    default: return value;
  }
}

/** Valores da URL para as variáveis com `source: "url"`: `?v.filial=mga`, lista pelo parâmetro repetido. */
export function urlValues(variables: readonly DashboardVariable[] | undefined, search: string): Record<string, unknown> {
  const params = new URLSearchParams(search);
  const out: Record<string, unknown> = {};
  for (const v of variables ?? []) {
    if (v.source !== 'url') continue;
    const all = params.getAll(URL_PREFIX + v.key);
    if (all.length === 0) continue;
    out[v.key] = v.type === 'list' ? all : all[0];
  }
  return out;
}

export interface ValueSources {
  /** Escolhas do usuário nos controles do painel. */
  control?: VariableValues;
  /** Propriedade `variables` do visualizador. */
  host?: VariableValues;
  /** Já filtrado por `source: "url"` (urlValues). */
  url?: VariableValues;
}

/**
 * Valores das variáveis (spec viewer, "Origem e precedência das variáveis"): escolha do usuário,
 * hospedeiro, URL e padrão do painel, nessa ordem. Cada valor é convertido pelo tipo; um valor que não
 * se encaixa cai para a próxima origem. Chave que o painel não declara, vinda do hospedeiro ou do
 * controle, vale como está: o painel pode usá-la em {{chave}}.
 */
export function resolveValues(variables: readonly DashboardVariable[] | undefined, sources: ValueSources, now: Date = new Date()): Record<string, unknown> {
  const out: Record<string, unknown> = {};
  for (const [key, w] of Object.entries(winningValues(variables, sources, now))) out[key] = w.value;
  return out;
}

/**
 * Para cada variável, o valor que venceu, convertido, e o valor bruto de origem (ex.: "thisMonth"),
 * que a barra de filtros usa para mostrar a opção escolhida.
 */
export function winningValues(variables: readonly DashboardVariable[] | undefined, sources: ValueSources, now: Date = new Date()): Record<string, { value: unknown; raw: unknown }> {
  const declared = new Map((variables ?? []).map((v) => [v.key, v]));
  const order = [sources.control, sources.host, sources.url];
  const keys = new Set<string>([...declared.keys()]);
  for (const s of [sources.control, sources.host]) for (const k of Object.keys(s ?? {})) keys.add(k);
  const out: Record<string, { value: unknown; raw: unknown }> = {};
  for (const key of keys) {
    const variable = declared.get(key);
    const candidates = [...order.map((s) => (s && Object.prototype.hasOwnProperty.call(s, key) ? s[key] : undefined)), variable?.default];
    for (const c of candidates) {
      const v = normalizeValue(variable, c, now);
      if (v !== undefined) { out[key] = { value: v, raw: c }; break; }
    }
  }
  return out;
}

/** Valores sem escolha do usuário nem URL: padrões e hospedeiro. */
export function initialValues(variables: readonly DashboardVariable[] | undefined, host: VariableValues | undefined, now: Date = new Date()): Record<string, unknown> {
  return resolveValues(variables, { host }, now);
}
