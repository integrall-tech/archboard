// Linguagem de expressões do blueprint (ADR-008 e adendo; docs/referencia/linguagem-de-expressoes.md).
// Interpretador próprio, sem eval nem Function: lexer, parser com validação e avaliador com contagem de
// operações. O mesmo comportamento do interpretador Java do núcleo, conferido pela suíte
// schema/expressoes/conformidade.json.

/** Valor da linguagem: o que vem de `valor` e `variaveis` e o que a expressão produz. */
export type Valor = null | number | string | boolean | readonly Valor[] | { readonly [k: string]: Valor };

export interface Limites {
  /** Profundidade máxima da árvore (`blueprint.max-expression-depth`). */
  profundidade: number;
  /** Operações por avaliação (`blueprint.max-expression-ops`). */
  operacoes: number;
  /** Tamanho de lista criada ou percorrida (`blueprint.max-list-size`). */
  lista: number;
}

export const LIMITES_PADRAO: Limites = { profundidade: 32, operacoes: 10_000, lista: 1000 };

export type MotivoDeErro =
  | 'sintaxe' | 'nome-desconhecido' | 'funcao-desconhecida' | 'argumentos' | 'propriedade-proibida' | 'profundidade'
  | 'predicado-fora-de-lugar' | 'tipo' | 'divisao-por-zero' | 'limite-operacoes' | 'limite-lista' | 'numero-invalido';

/** Erro de validação (ao digitar e ao salvar) ou de execução (no visualizador). */
export class ErroDeExpressao extends Error {
  constructor(readonly tipo: 'validacao' | 'execucao', readonly motivo: MotivoDeErro, readonly posicao?: number) {
    super(`${tipo}: ${motivo}${posicao !== undefined ? ` @${posicao}` : ''}`);
  }
}

/** Contexto de avaliação: o dado da porta e as variáveis globais. */
export interface Contexto {
  valor: Valor;
  variaveis: Readonly<Record<string, Valor>>;
}

// ---------------------------------------------------------------------------------------------------------
// Lexer

type Token =
  | { t: 'num'; v: number; p: number }
  | { t: 'txt'; v: string; p: number }
  | { t: 'nome'; v: string; p: number }
  | { t: 'chave'; v: string; p: number }
  | { t: 'op'; v: string; p: number }
  | { t: 'fim'; p: number };

const PALAVRAS = new Set(['verdadeiro', 'falso', 'nulo', 'e', 'ou', 'não', 'nao']);
const OPERADORES = ['=>', '==', '!=', '<=', '>=', '&&', '||', '<', '>', '+', '-', '*', '/', '%', '!', '(', ')', '[', ']', ',', '.'];
const LETRA = /[\p{L}_]/u;
const LETRA_OU_DIGITO = /[\p{L}\p{N}_]/u;

function erroDeSintaxe(p: number): never {
  throw new ErroDeExpressao('validacao', 'sintaxe', p);
}

function lexer(s: string): Token[] {
  const out: Token[] = [];
  let i = 0;
  while (i < s.length) {
    const c = s[i]!;
    if (c === ' ' || c === '\t' || c === '\n' || c === '\r') { i++; continue; }
    if (c >= '0' && c <= '9') {
      const ini = i;
      while (i < s.length && s[i]! >= '0' && s[i]! <= '9') i++;
      if (s[i] === '.' && s[i + 1] !== undefined && s[i + 1]! >= '0' && s[i + 1]! <= '9') {
        i++;
        while (i < s.length && s[i]! >= '0' && s[i]! <= '9') i++;
      }
      // Número colado a letra (1e5, 2x) não é número válido.
      if (i < s.length && LETRA_OU_DIGITO.test(s[i]!)) erroDeSintaxe(i);
      out.push({ t: 'num', v: Number(s.slice(ini, i)), p: ini });
      continue;
    }
    if (c === '"' || c === "'") {
      const ini = i;
      let v = '';
      i++;
      for (;;) {
        if (i >= s.length) erroDeSintaxe(ini);
        const d = s[i]!;
        if (d === c) { i++; break; }
        if (d === '\\') {
          const e = s[i + 1];
          const mapa: Record<string, string> = { '\\': '\\', '"': '"', "'": "'", n: '\n', t: '\t' };
          if (e === undefined || !(e in mapa)) erroDeSintaxe(i);
          v += mapa[e];
          i += 2;
          continue;
        }
        v += d;
        i++;
      }
      out.push({ t: 'txt', v, p: ini });
      continue;
    }
    if (LETRA.test(c)) {
      const ini = i;
      while (i < s.length && LETRA_OU_DIGITO.test(s[i]!)) i++;
      const v = s.slice(ini, i);
      out.push(PALAVRAS.has(v) ? { t: 'chave', v, p: ini } : { t: 'nome', v, p: ini });
      continue;
    }
    const op = OPERADORES.find((o) => s.startsWith(o, i));
    if (!op) erroDeSintaxe(i);
    out.push({ t: 'op', v: op, p: i });
    i += op.length;
  }
  out.push({ t: 'fim', p: s.length });
  return out;
}

// ---------------------------------------------------------------------------------------------------------
// Árvore e parser

type No =
  | { k: 'lit'; v: Valor; p: number }
  | { k: 'lista'; itens: No[]; p: number }
  | { k: 'grupo'; a: No; p: number }
  | { k: 'nome'; nome: string; p: number }
  | { k: 'campo'; alvo: No; nome: string; p: number }
  | { k: 'indice'; alvo: No; indice: No; p: number }
  | { k: 'chamada'; nome: string; args: No[]; p: number }
  | { k: 'pred'; param: string; corpo: No; p: number }
  | { k: 'bin'; op: string; a: No; b: No; p: number }
  | { k: 'un'; op: string; a: No; p: number };

/** Aridade das funções: [mínimo, máximo]; as de lista com predicado no segundo argumento. */
const FUNCOES: Record<string, [number, number]> = {
  se: [3, 3], maiusculas: [1, 1], minusculas: [1, 1], contem: [2, 2], tamanho: [1, 1], texto: [1, 1], formatar: [2, 2],
  arredondar: [1, 2], abs: [1, 1], min: [2, 2], max: [2, 2], numero: [1, 1], somar: [1, 1], media: [1, 1], contar: [1, 1],
  primeiro: [1, 1], ultimo: [1, 1], filtrar: [2, 2], mapear: [2, 2], algum: [2, 2], todos: [2, 2], hoje: [0, 0], agora: [0, 0],
};
const COM_PREDICADO = new Set(['filtrar', 'mapear', 'algum', 'todos']);
const RESERVADOS = new Set(['valor', 'variaveis']);
/** Guarda contra pilha estourada antes da conferência de profundidade. */
const ANINHAMENTO_MAXIMO = 512;

class Parser {
  private i = 0;
  private nivel = 0;
  constructor(private readonly ts: Token[]) {}

  private get atual(): Token { return this.ts[this.i]!; }
  private ehOp(v: string): boolean { const t = this.atual; return t.t === 'op' && t.v === v; }
  private ehChave(...vs: string[]): boolean { const t = this.atual; return t.t === 'chave' && vs.includes(t.v); }
  private esperar(v: string): void { if (!this.ehOp(v)) erroDeSintaxe(this.atual.p); this.i++; }

  tudo(): No {
    if (this.atual.t === 'fim') erroDeSintaxe(0);
    const no = this.expr();
    const resto: Token = this.ts[this.i]!;
    if (resto.t !== 'fim') erroDeSintaxe(resto.p);
    return no;
  }

  private descer<T>(f: () => T): T {
    if (++this.nivel > ANINHAMENTO_MAXIMO) throw new ErroDeExpressao('validacao', 'profundidade', this.atual.p);
    try { return f(); } finally { this.nivel--; }
  }

  private expr(): No { return this.descer(() => this.ou()); }

  private ou(): No {
    let a = this.e();
    while (this.ehChave('ou') || this.ehOp('||')) {
      const p = this.atual.p; this.i++;
      a = { k: 'bin', op: 'ou', a, b: this.e(), p };
    }
    return a;
  }

  private e(): No {
    let a = this.nao();
    while (this.ehChave('e') || this.ehOp('&&')) {
      const p = this.atual.p; this.i++;
      a = { k: 'bin', op: 'e', a, b: this.nao(), p };
    }
    return a;
  }

  private nao(): No {
    if (this.ehChave('não', 'nao') || this.ehOp('!')) {
      const p = this.atual.p; this.i++;
      return this.descer(() => ({ k: 'un', op: 'não', a: this.nao(), p }));
    }
    return this.comparacao();
  }

  private comparacao(): No {
    const a = this.soma();
    const t = this.atual;
    if (t.t === 'op' && ['==', '!=', '<', '<=', '>', '>='].includes(t.v)) {
      this.i++;
      const b = this.soma();
      const u = this.atual;
      if (u.t === 'op' && ['==', '!=', '<', '<=', '>', '>='].includes(u.v)) erroDeSintaxe(u.p);
      return { k: 'bin', op: t.v, a, b, p: t.p };
    }
    return a;
  }

  private soma(): No {
    let a = this.produto();
    while (this.ehOp('+') || this.ehOp('-')) {
      const t = this.atual as { v: string; p: number }; this.i++;
      a = { k: 'bin', op: t.v, a, b: this.produto(), p: t.p };
    }
    return a;
  }

  private produto(): No {
    let a = this.unario();
    while (this.ehOp('*') || this.ehOp('/') || this.ehOp('%')) {
      const t = this.atual as { v: string; p: number }; this.i++;
      a = { k: 'bin', op: t.v, a, b: this.unario(), p: t.p };
    }
    return a;
  }

  private unario(): No {
    if (this.ehOp('-')) {
      const p = this.atual.p; this.i++;
      return this.descer(() => ({ k: 'un', op: '-', a: this.unario(), p }));
    }
    return this.posfixo();
  }

  private posfixo(): No {
    let a = this.primario();
    for (;;) {
      if (this.ehOp('.')) {
        const p = this.atual.p; this.i++;
        const n = this.atual;
        if (n.t !== 'nome' && n.t !== 'chave') erroDeSintaxe(n.p);
        this.i++;
        a = { k: 'campo', alvo: a, nome: n.v, p };
      } else if (this.ehOp('[')) {
        const p = this.atual.p; this.i++;
        const indice = this.expr();
        this.esperar(']');
        a = { k: 'indice', alvo: a, indice, p };
      } else if (this.ehOp('(')) {
        // Chamada só de função pelo nome (valor.total() é erro).
        erroDeSintaxe(this.atual.p);
      } else {
        return a;
      }
    }
  }

  private primario(): No {
    const t = this.atual;
    if (t.t === 'num') { this.i++; return { k: 'lit', v: t.v, p: t.p }; }
    if (t.t === 'txt') { this.i++; return { k: 'lit', v: t.v, p: t.p }; }
    if (t.t === 'chave' && (t.v === 'verdadeiro' || t.v === 'falso' || t.v === 'nulo')) {
      this.i++;
      return { k: 'lit', v: t.v === 'nulo' ? null : t.v === 'verdadeiro', p: t.p };
    }
    if (this.ehOp('[')) {
      this.i++;
      const itens: No[] = [];
      if (!this.ehOp(']')) {
        itens.push(this.expr());
        while (this.ehOp(',')) { this.i++; itens.push(this.expr()); }
      }
      this.esperar(']');
      return { k: 'lista', itens, p: t.p };
    }
    if (this.ehOp('(')) {
      this.i++;
      const a = this.expr();
      this.esperar(')');
      return { k: 'grupo', a, p: t.p };
    }
    if (t.t === 'nome') {
      this.i++;
      const prox = this.atual;
      if (prox.t === 'op' && prox.v === '=>') {
        if (RESERVADOS.has(t.v)) erroDeSintaxe(t.p);
        this.i++;
        return { k: 'pred', param: t.v, corpo: this.expr(), p: t.p };
      }
      if (prox.t === 'op' && prox.v === '(') {
        this.i++;
        const args: No[] = [];
        if (!this.ehOp(')')) {
          args.push(this.expr());
          while (this.ehOp(',')) { this.i++; args.push(this.expr()); }
        }
        this.esperar(')');
        return { k: 'chamada', nome: t.v, args, p: t.p };
      }
      return { k: 'nome', nome: t.v, p: t.p };
    }
    erroDeSintaxe(t.p);
  }
}

const PROPRIEDADES_PROIBIDAS = new Set(['constructor', 'prototype']);
const proibida = (nome: string) => PROPRIEDADES_PROIBIDAS.has(nome) || nome.startsWith('__');

function profundidade(no: No): number {
  switch (no.k) {
    case 'lit': case 'nome': return 1;
    case 'lista': return 1 + Math.max(0, ...no.itens.map(profundidade));
    case 'grupo': case 'un': return 1 + profundidade(no.a);
    case 'campo': return 1 + profundidade(no.alvo);
    case 'indice': return 1 + Math.max(profundidade(no.alvo), profundidade(no.indice));
    case 'chamada': return 1 + Math.max(0, ...no.args.map(profundidade));
    case 'pred': return 1 + profundidade(no.corpo);
    case 'bin': return 1 + Math.max(profundidade(no.a), profundidade(no.b));
  }
}

/** Confere nomes, funções, propriedades e predicados (erros de validação, na ordem da árvore). */
function conferir(no: No, escopo: ReadonlySet<string>, predicadoPermitido = false): void {
  switch (no.k) {
    case 'lit': return;
    case 'nome':
      if (!RESERVADOS.has(no.nome) && !escopo.has(no.nome)) throw new ErroDeExpressao('validacao', 'nome-desconhecido', no.p);
      return;
    case 'lista': no.itens.forEach((x) => conferir(x, escopo)); return;
    case 'grupo': case 'un': conferir(no.a, escopo); return;
    case 'campo':
      conferir(no.alvo, escopo);
      if (proibida(no.nome)) throw new ErroDeExpressao('validacao', 'propriedade-proibida', no.p);
      return;
    case 'indice':
      conferir(no.alvo, escopo);
      if (no.indice.k === 'lit' && typeof no.indice.v === 'string' && proibida(no.indice.v)) {
        throw new ErroDeExpressao('validacao', 'propriedade-proibida', no.p);
      }
      conferir(no.indice, escopo);
      return;
    case 'bin': conferir(no.a, escopo); conferir(no.b, escopo); return;
    case 'pred': {
      if (!predicadoPermitido) throw new ErroDeExpressao('validacao', 'predicado-fora-de-lugar', no.p);
      conferir(no.corpo, new Set([...escopo, no.param]));
      return;
    }
    case 'chamada': {
      const aridade = FUNCOES[no.nome];
      if (!aridade) throw new ErroDeExpressao('validacao', 'funcao-desconhecida', no.p);
      if (no.args.length < aridade[0] || no.args.length > aridade[1]) throw new ErroDeExpressao('validacao', 'argumentos', no.p);
      const comPredicado = COM_PREDICADO.has(no.nome);
      no.args.forEach((x, i) => {
        if (comPredicado && i === 1) {
          if (x.k !== 'pred') throw new ErroDeExpressao('validacao', 'argumentos', x.p);
          conferir(x, escopo, true);
        } else {
          conferir(x, escopo);
        }
      });
    }
  }
}

/** Expressão já validada, pronta para avaliar quantas vezes for preciso. */
export interface Expressao {
  readonly texto: string;
  avaliar(ctx: Contexto, limites?: Limites): Valor;
}

/** Valida e prepara a expressão; erro de validação sai como ErroDeExpressao. */
export function compilar(texto: string, limites: Limites = LIMITES_PADRAO): Expressao {
  const no = new Parser(lexer(texto)).tudo();
  if (profundidade(no) > limites.profundidade) throw new ErroDeExpressao('validacao', 'profundidade', no.p);
  conferir(no, new Set());
  return { texto, avaliar: (ctx, lim = limites) => new Avaliador(ctx, lim).avaliar(no, new Map()) };
}

/** Erro de validação da expressão, ou `null` quando ela é válida (para o editor, ao digitar). */
export function validar(texto: string, limites: Limites = LIMITES_PADRAO): ErroDeExpressao | null {
  try { compilar(texto, limites); return null; } catch (e) {
    if (e instanceof ErroDeExpressao) return e;
    throw e;
  }
}

// ---------------------------------------------------------------------------------------------------------
// Avaliação

const execucao = (motivo: MotivoDeErro, p?: number): never => { throw new ErroDeExpressao('execucao', motivo, p); };
const ehLista = (v: Valor): v is readonly Valor[] => Array.isArray(v);
const ehObjeto = (v: Valor): v is { readonly [k: string]: Valor } => v !== null && typeof v === 'object' && !Array.isArray(v);
const normal = (v: unknown): Valor => (v === undefined ? null : (v as Valor));

/** Campo próprio de um objeto (nunca do protótipo); ausente ou proibido é `nulo`. */
function campo(alvo: Valor, nome: string): Valor {
  if (!ehObjeto(alvo) || proibida(nome)) return null;
  return Object.prototype.hasOwnProperty.call(alvo, nome) ? normal(alvo[nome]) : null;
}

/** Número em texto, sem notação exponencial e sem `.0` em inteiros. */
export function numeroEmTexto(n: number): string {
  if (Object.is(n, -0)) return '0';
  const s = String(n);
  if (!/e/i.test(s)) return s;
  const [m, e] = s.toLowerCase().split('e') as [string, string];
  const neg = m.startsWith('-');
  const [int, frac = ''] = (neg ? m.slice(1) : m).split('.') as [string, string?];
  const exp = Number(e);
  const digitos = int + frac;
  const ponto = int.length + exp;
  let r: string;
  if (ponto <= 0) r = `0.${'0'.repeat(-ponto)}${digitos}`;
  else if (ponto >= digitos.length) r = digitos + '0'.repeat(ponto - digitos.length);
  else r = `${digitos.slice(0, ponto)}.${digitos.slice(ponto)}`;
  return (neg ? '-' : '') + r;
}

/** Arredondamento com meia unidade para cima sobre o valor binário exato, como o BigDecimal HALF_UP do Java. */
function fixo(n: number, casas: number): string {
  const s = n.toFixed(casas);
  return /^-0(\.0+)?$/.test(s) ? s.slice(1) : s;
}

class Avaliador {
  private ops = 0;
  constructor(private readonly ctx: Contexto, private readonly limites: Limites) {}

  private passo(n = 1): void {
    this.ops += n;
    if (this.ops > this.limites.operacoes) execucao('limite-operacoes');
  }

  private lista(v: Valor, p: number): readonly Valor[] {
    if (!ehLista(v)) execucao('tipo', p);
    if ((v as readonly Valor[]).length > this.limites.lista) execucao('limite-lista', p);
    return v as readonly Valor[];
  }

  private numero(v: Valor, p: number): number {
    if (typeof v !== 'number') execucao('tipo', p);
    return v as number;
  }

  private texto(v: Valor, p: number): string {
    if (typeof v !== 'string') execucao('tipo', p);
    return v as string;
  }

  private booleano(v: Valor, p: number): boolean {
    if (typeof v !== 'boolean') execucao('tipo', p);
    return v as boolean;
  }

  private finito(n: number, p: number): number {
    if (!Number.isFinite(n)) execucao('numero-invalido', p);
    return n;
  }

  avaliar(no: No, locais: ReadonlyMap<string, Valor>): Valor {
    this.passo();
    switch (no.k) {
      case 'lit': return no.v;
      case 'grupo': return this.avaliar(no.a, locais);
      case 'nome':
        if (locais.has(no.nome)) return locais.get(no.nome)!;
        return no.nome === 'valor' ? normal(this.ctx.valor) : (this.ctx.variaveis as Valor);
      case 'lista': {
        if (no.itens.length > this.limites.lista) execucao('limite-lista', no.p);
        return no.itens.map((x) => this.avaliar(x, locais));
      }
      case 'campo': return campo(this.avaliar(no.alvo, locais), no.nome);
      case 'indice': {
        const alvo = this.avaliar(no.alvo, locais);
        const i = this.avaliar(no.indice, locais);
        if (ehLista(alvo) && typeof i === 'number' && Number.isInteger(i) && i >= 0 && i < alvo.length) return normal(alvo[i]);
        if (ehObjeto(alvo) && typeof i === 'string') return campo(alvo, i);
        return null;
      }
      case 'un': {
        const a = this.avaliar(no.a, locais);
        return no.op === '-' ? -this.numero(a, no.p) : !this.booleano(a, no.p);
      }
      case 'bin': return this.binario(no, locais);
      case 'pred': return execucao('tipo', no.p);
      case 'chamada': return this.chamada(no, locais);
    }
  }

  private binario(no: Extract<No, { k: 'bin' }>, locais: ReadonlyMap<string, Valor>): Valor {
    if (no.op === 'e' || no.op === 'ou') {
      const a = this.booleano(this.avaliar(no.a, locais), no.p);
      if (no.op === 'e' ? !a : a) return a;
      return this.booleano(this.avaliar(no.b, locais), no.p);
    }
    const a = this.avaliar(no.a, locais);
    const b = this.avaliar(no.b, locais);
    switch (no.op) {
      case '==': case '!=': {
        if (ehLista(a) || ehObjeto(a) || ehLista(b) || ehObjeto(b)) execucao('tipo', no.p);
        const igual = a === b;
        return no.op === '==' ? igual : !igual;
      }
      case '<': case '<=': case '>': case '>=': {
        if (!((typeof a === 'number' && typeof b === 'number') || (typeof a === 'string' && typeof b === 'string'))) execucao('tipo', no.p);
        const x = a as number | string; const y = b as number | string;
        return no.op === '<' ? x < y : no.op === '<=' ? x <= y : no.op === '>' ? x > y : x >= y;
      }
      case '+':
        if (typeof a === 'string' && typeof b === 'string') return a + b;
        return this.finito(this.numero(a, no.p) + this.numero(b, no.p), no.p);
      case '-': return this.finito(this.numero(a, no.p) - this.numero(b, no.p), no.p);
      case '*': return this.finito(this.numero(a, no.p) * this.numero(b, no.p), no.p);
      default: {
        const x = this.numero(a, no.p); const y = this.numero(b, no.p);
        if (y === 0) execucao('divisao-por-zero', no.p);
        return this.finito(no.op === '/' ? x / y : x % y, no.p);
      }
    }
  }

  private chamada(no: Extract<No, { k: 'chamada' }>, locais: ReadonlyMap<string, Valor>): Valor {
    const p = no.p;
    if (no.nome === 'se') {
      const c = this.booleano(this.avaliar(no.args[0]!, locais), p);
      return this.avaliar(no.args[c ? 1 : 2]!, locais);
    }
    if (COM_PREDICADO.has(no.nome)) {
      const l = this.lista(this.avaliar(no.args[0]!, locais), p);
      const pred = no.args[1] as Extract<No, { k: 'pred' }>;
      const aplicar = (x: Valor) => { this.passo(); return this.avaliar(pred.corpo, new Map([...locais, [pred.param, x]])); };
      switch (no.nome) {
        case 'mapear': return l.map(aplicar);
        case 'filtrar': return l.filter((x) => this.booleano(aplicar(x), p));
        case 'algum': for (const x of l) { if (this.booleano(aplicar(x), p)) return true; } return false;
        default: for (const x of l) { if (!this.booleano(aplicar(x), p)) return false; } return true;
      }
    }
    const args = no.args.map((x) => this.avaliar(x, locais));
    const [a, b] = args as [Valor, Valor];
    switch (no.nome) {
      case 'maiusculas': return this.texto(a, p).toUpperCase();
      case 'minusculas': return this.texto(a, p).toLowerCase();
      case 'contem': return this.texto(a, p).includes(this.texto(b, p));
      case 'tamanho': return typeof a === 'string' ? a.length : this.lista(a, p).length;
      case 'texto':
        if (a === null) return '';
        if (typeof a === 'boolean') return a ? 'verdadeiro' : 'falso';
        if (typeof a === 'string') return a;
        return numeroEmTexto(this.numero(a, p));
      case 'formatar': return fixo(this.numero(a, p), this.casas(b, p));
      case 'arredondar': {
        const r = Number(fixo(this.numero(a, p), args.length > 1 ? this.casas(b, p) : 0));
        return Object.is(r, -0) ? 0 : r;
      }
      case 'abs': return Math.abs(this.numero(a, p));
      case 'min': return Math.min(this.numero(a, p), this.numero(b, p));
      case 'max': return Math.max(this.numero(a, p), this.numero(b, p));
      case 'numero': {
        const t = this.texto(a, p).trim();
        return /^-?\d+(\.\d+)?$/.test(t) ? Number(t) : null;
      }
      case 'somar': case 'media': {
        const l = this.lista(a, p);
        let soma = 0;
        for (const x of l) { this.passo(); soma += this.numero(x, p); }
        if (no.nome === 'somar') return this.finito(soma, p);
        return l.length === 0 ? null : this.finito(soma / l.length, p);
      }
      case 'contar': return this.lista(a, p).length;
      case 'primeiro': { const l = this.lista(a, p); return l.length ? normal(l[0]) : null; }
      case 'ultimo': { const l = this.lista(a, p); return l.length ? normal(l[l.length - 1]) : null; }
      case 'hoje': {
        const d = new Date();
        return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
      }
      case 'agora': return new Date().toISOString();
      default: return execucao('tipo', p);
    }
  }

  private casas(v: Valor, p: number): number {
    const n = this.numero(v, p);
    if (!Number.isInteger(n) || n < 0 || n > 10) execucao('tipo', p);
    return n;
  }
}
