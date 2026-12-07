/// Linguagem de expressões do blueprint (tarefa 4.2; ADR-008 e adendo; docs/referencia/linguagem-de-expressoes.md).
///
/// Interpretador próprio, sem `dart:mirrors` e sem execução de código: lexer, parser com validação e avaliador com
/// contagem de operações. Porte do interpretador TypeScript (`web/archboard-react/src/blueprint/expressoes.ts`), com o
/// mesmo comportamento conferido pela suíte `schema/expressoes/conformidade.json` (tarefa 4.3), que também roda no Java.
///
/// Números seguem o JavaScript: todo número é `double` (sem estouro de inteiro), o resto tem o sinal do dividendo
/// (`remainder`, não o `%` euclidiano do Dart) e o texto de um inteiro sai sem `.0` e sem expoente.
library;

/// Limites da avaliação, do catálogo (RFC-005): `blueprint.max-expression-depth`, `blueprint.max-expression-ops` e
/// `blueprint.max-list-size`.
class Limites {
  const Limites({this.profundidade = 32, this.operacoes = 10000, this.lista = 1000});

  final int profundidade;
  final int operacoes;
  final int lista;
}

const limitesPadrao = Limites();

/// Erro de validação (ao abrir o painel) ou de execução, com o `motivo` estável da referência.
class ErroDeExpressao implements Exception {
  const ErroDeExpressao(this.tipo, this.motivo, [this.posicao]);

  /// `validacao` ou `execucao`.
  final String tipo;

  /// `sintaxe`, `nome-desconhecido`, `funcao-desconhecida`, `argumentos`, `propriedade-proibida`, `profundidade`,
  /// `predicado-fora-de-lugar`, `tipo`, `divisao-por-zero`, `limite-operacoes`, `limite-lista` ou `numero-invalido`.
  final String motivo;
  final int? posicao;

  @override
  String toString() => '$tipo: $motivo${posicao != null ? ' @$posicao' : ''}';
}

Never _sintaxe(int p) => throw ErroDeExpressao('validacao', 'sintaxe', p);
Never _execucao(String motivo, [int? p]) => throw ErroDeExpressao('execucao', motivo, p);

// -----------------------------------------------------------------------------------------------------------------
// Lexer

enum _T { num, txt, nome, chave, op, fim }

class _Token {
  const _Token(this.t, this.v, this.p);
  final _T t;
  final Object? v;
  final int p;
  String get s => v as String;
}

const _palavras = {'verdadeiro', 'falso', 'nulo', 'e', 'ou', 'não', 'nao'};
const _operadores = ['=>', '==', '!=', '<=', '>=', '&&', '||', '<', '>', '+', '-', '*', '/', '%', '!', '(', ')', '[', ']', ',', '.'];
final _letra = RegExp(r'[\p{L}_]', unicode: true);
final _letraOuDigito = RegExp(r'[\p{L}\p{N}_]', unicode: true);
const _escapes = {r'\': r'\', '"': '"', "'": "'", 'n': '\n', 't': '\t'};

bool _digito(String s, int i) => i < s.length && s.codeUnitAt(i) >= 0x30 && s.codeUnitAt(i) <= 0x39;

/// Caractere na posição `i`, com o par substituto inteiro (as classes `\p{L}` valem para o caractere, não para a metade).
String _caractere(String s, int i) {
  final c = s.codeUnitAt(i);
  return c >= 0xD800 && c <= 0xDBFF && i + 1 < s.length ? s.substring(i, i + 2) : s[i];
}

List<_Token> _lexer(String s) {
  final out = <_Token>[];
  var i = 0;
  while (i < s.length) {
    final c = s[i];
    if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
      i++;
      continue;
    }
    if (_digito(s, i)) {
      final ini = i;
      while (_digito(s, i)) {
        i++;
      }
      if (i < s.length && s[i] == '.' && _digito(s, i + 1)) {
        i++;
        while (_digito(s, i)) {
          i++;
        }
      }
      // Número colado a letra (1e5, 2x) não é número válido.
      if (i < s.length && _letraOuDigito.hasMatch(_caractere(s, i))) _sintaxe(i);
      out.add(_Token(_T.num, double.parse(s.substring(ini, i)), ini));
      continue;
    }
    if (c == '"' || c == "'") {
      final ini = i;
      final v = StringBuffer();
      i++;
      for (;;) {
        if (i >= s.length) _sintaxe(ini);
        final d = s[i];
        if (d == c) {
          i++;
          break;
        }
        if (d == r'\') {
          final e = i + 1 < s.length ? _escapes[s[i + 1]] : null;
          if (e == null) _sintaxe(i);
          v.write(e);
          i += 2;
          continue;
        }
        v.write(d);
        i++;
      }
      out.add(_Token(_T.txt, v.toString(), ini));
      continue;
    }
    if (_letra.hasMatch(_caractere(s, i))) {
      final ini = i;
      while (i < s.length && _letraOuDigito.hasMatch(_caractere(s, i))) {
        i += _caractere(s, i).length;
      }
      final v = s.substring(ini, i);
      out.add(_Token(_palavras.contains(v) ? _T.chave : _T.nome, v, ini));
      continue;
    }
    final op = _operadores.where((o) => s.startsWith(o, i)).firstOrNull;
    if (op == null) _sintaxe(i);
    out.add(_Token(_T.op, op, i));
    i += op.length;
  }
  out.add(_Token(_T.fim, null, s.length));
  return out;
}

// -----------------------------------------------------------------------------------------------------------------
// Árvore e parser

sealed class _No {
  const _No(this.p);
  final int p;
}

class _Lit extends _No {
  const _Lit(this.v, super.p);
  final Object? v;
}

class _Lista extends _No {
  const _Lista(this.itens, super.p);
  final List<_No> itens;
}

class _Grupo extends _No {
  const _Grupo(this.a, super.p);
  final _No a;
}

class _Nome extends _No {
  const _Nome(this.nome, super.p);
  final String nome;
}

class _Campo extends _No {
  const _Campo(this.alvo, this.nome, super.p);
  final _No alvo;
  final String nome;
}

class _Indice extends _No {
  const _Indice(this.alvo, this.indice, super.p);
  final _No alvo, indice;
}

class _Chamada extends _No {
  const _Chamada(this.nome, this.args, super.p);
  final String nome;
  final List<_No> args;
}

class _Pred extends _No {
  const _Pred(this.param, this.corpo, super.p);
  final String param;
  final _No corpo;
}

class _Bin extends _No {
  const _Bin(this.op, this.a, this.b, super.p);
  final String op;
  final _No a, b;
}

class _Un extends _No {
  const _Un(this.op, this.a, super.p);
  final String op;
  final _No a;
}

/// Aridade das funções: (mínimo, máximo); as de lista com predicado no segundo argumento.
const _funcoes = {
  'se': (3, 3), 'maiusculas': (1, 1), 'minusculas': (1, 1), 'contem': (2, 2), 'tamanho': (1, 1), 'texto': (1, 1),
  'formatar': (2, 2), 'arredondar': (1, 2), 'abs': (1, 1), 'min': (2, 2), 'max': (2, 2), 'numero': (1, 1),
  'somar': (1, 1), 'media': (1, 1), 'contar': (1, 1), 'primeiro': (1, 1), 'ultimo': (1, 1), 'filtrar': (2, 2),
  'mapear': (2, 2), 'algum': (2, 2), 'todos': (2, 2), 'hoje': (0, 0), 'agora': (0, 0),
};
const _comPredicado = {'filtrar', 'mapear', 'algum', 'todos'};
const _reservados = {'valor', 'variaveis'};
const _comparacoes = {'==', '!=', '<', '<=', '>', '>='};

/// Guarda contra pilha estourada antes da conferência de profundidade.
const _aninhamentoMaximo = 512;

class _Parser {
  _Parser(this.ts);
  final List<_Token> ts;
  var i = 0;
  var nivel = 0;

  _Token get atual => ts[i];
  bool ehOp(String v) => atual.t == _T.op && atual.v == v;
  bool ehChave(Set<String> vs) => atual.t == _T.chave && vs.contains(atual.v);
  void esperar(String v) {
    if (!ehOp(v)) _sintaxe(atual.p);
    i++;
  }

  _No tudo() {
    if (atual.t == _T.fim) _sintaxe(0);
    final no = expr();
    if (atual.t != _T.fim) _sintaxe(atual.p);
    return no;
  }

  T descer<T>(T Function() f) {
    if (++nivel > _aninhamentoMaximo) throw ErroDeExpressao('validacao', 'profundidade', atual.p);
    try {
      return f();
    } finally {
      nivel--;
    }
  }

  _No expr() => descer(ou);

  _No ou() {
    var a = e();
    while (ehChave(const {'ou'}) || ehOp('||')) {
      final p = atual.p;
      i++;
      a = _Bin('ou', a, e(), p);
    }
    return a;
  }

  _No e() {
    var a = nao();
    while (ehChave(const {'e'}) || ehOp('&&')) {
      final p = atual.p;
      i++;
      a = _Bin('e', a, nao(), p);
    }
    return a;
  }

  _No nao() {
    if (ehChave(const {'não', 'nao'}) || ehOp('!')) {
      final p = atual.p;
      i++;
      return descer(() => _Un('não', nao(), p));
    }
    return comparacao();
  }

  _No comparacao() {
    final a = soma();
    final t = atual;
    if (t.t == _T.op && _comparacoes.contains(t.v)) {
      i++;
      final b = soma();
      if (atual.t == _T.op && _comparacoes.contains(atual.v)) _sintaxe(atual.p);
      return _Bin(t.s, a, b, t.p);
    }
    return a;
  }

  _No soma() {
    var a = produto();
    while (ehOp('+') || ehOp('-')) {
      final t = atual;
      i++;
      a = _Bin(t.s, a, produto(), t.p);
    }
    return a;
  }

  _No produto() {
    var a = unario();
    while (ehOp('*') || ehOp('/') || ehOp('%')) {
      final t = atual;
      i++;
      a = _Bin(t.s, a, unario(), t.p);
    }
    return a;
  }

  _No unario() {
    if (ehOp('-')) {
      final p = atual.p;
      i++;
      return descer(() => _Un('-', unario(), p));
    }
    return posfixo();
  }

  _No posfixo() {
    var a = primario();
    for (;;) {
      if (ehOp('.')) {
        final p = atual.p;
        i++;
        final n = atual;
        if (n.t != _T.nome && n.t != _T.chave) _sintaxe(n.p);
        i++;
        a = _Campo(a, n.s, p);
      } else if (ehOp('[')) {
        final p = atual.p;
        i++;
        final indice = expr();
        esperar(']');
        a = _Indice(a, indice, p);
      } else if (ehOp('(')) {
        // Chamada só de função pelo nome (valor.total() é erro).
        _sintaxe(atual.p);
      } else {
        return a;
      }
    }
  }

  List<_No> argumentos(String fecha) {
    final itens = <_No>[];
    if (!ehOp(fecha)) {
      itens.add(expr());
      while (ehOp(',')) {
        i++;
        itens.add(expr());
      }
    }
    esperar(fecha);
    return itens;
  }

  _No primario() {
    final t = atual;
    switch (t.t) {
      case _T.num || _T.txt:
        i++;
        return _Lit(t.v, t.p);
      case _T.chave when t.v == 'verdadeiro' || t.v == 'falso' || t.v == 'nulo':
        i++;
        return _Lit(t.v == 'nulo' ? null : t.v == 'verdadeiro', t.p);
      case _T.op when t.v == '[':
        i++;
        return _Lista(argumentos(']'), t.p);
      case _T.op when t.v == '(':
        i++;
        final a = expr();
        esperar(')');
        return _Grupo(a, t.p);
      case _T.nome:
        i++;
        if (ehOp('=>')) {
          if (_reservados.contains(t.v)) _sintaxe(t.p);
          i++;
          return _Pred(t.s, expr(), t.p);
        }
        if (ehOp('(')) {
          i++;
          return _Chamada(t.s, argumentos(')'), t.p);
        }
        return _Nome(t.s, t.p);
      default:
        _sintaxe(t.p);
    }
  }
}

bool _proibida(String nome) => nome == 'constructor' || nome == 'prototype' || nome.startsWith('__');

int _maior(Iterable<int> xs) => xs.fold(0, (a, b) => a > b ? a : b);

int _profundidade(_No no) => switch (no) {
      _Lit() || _Nome() => 1,
      _Lista(:final itens) => 1 + _maior(itens.map(_profundidade)),
      _Grupo(:final a) || _Un(:final a) => 1 + _profundidade(a),
      _Campo(:final alvo) => 1 + _profundidade(alvo),
      _Indice(:final alvo, :final indice) => 1 + _maior([_profundidade(alvo), _profundidade(indice)]),
      _Chamada(:final args) => 1 + _maior(args.map(_profundidade)),
      _Pred(:final corpo) => 1 + _profundidade(corpo),
      _Bin(:final a, :final b) => 1 + _maior([_profundidade(a), _profundidade(b)]),
    };

/// Confere nomes, funções, propriedades e predicados (erros de validação, na ordem da árvore).
void _conferir(_No no, Set<String> escopo, [bool predicadoPermitido = false]) {
  switch (no) {
    case _Lit():
      return;
    case _Nome(:final nome):
      if (!_reservados.contains(nome) && !escopo.contains(nome)) {
        throw ErroDeExpressao('validacao', 'nome-desconhecido', no.p);
      }
    case _Lista(:final itens):
      for (final x in itens) {
        _conferir(x, escopo);
      }
    case _Grupo(:final a) || _Un(:final a):
      _conferir(a, escopo);
    case _Campo(:final alvo, :final nome):
      _conferir(alvo, escopo);
      if (_proibida(nome)) throw ErroDeExpressao('validacao', 'propriedade-proibida', no.p);
    case _Indice(:final alvo, :final indice):
      _conferir(alvo, escopo);
      if (indice is _Lit && indice.v is String && _proibida(indice.v as String)) {
        throw ErroDeExpressao('validacao', 'propriedade-proibida', no.p);
      }
      _conferir(indice, escopo);
    case _Bin(:final a, :final b):
      _conferir(a, escopo);
      _conferir(b, escopo);
    case _Pred(:final param, :final corpo):
      if (!predicadoPermitido) throw ErroDeExpressao('validacao', 'predicado-fora-de-lugar', no.p);
      _conferir(corpo, {...escopo, param});
    case _Chamada(:final nome, :final args):
      final aridade = _funcoes[nome];
      if (aridade == null) throw ErroDeExpressao('validacao', 'funcao-desconhecida', no.p);
      if (args.length < aridade.$1 || args.length > aridade.$2) throw ErroDeExpressao('validacao', 'argumentos', no.p);
      final comPredicado = _comPredicado.contains(nome);
      for (var k = 0; k < args.length; k++) {
        final x = args[k];
        if (comPredicado && k == 1) {
          if (x is! _Pred) throw ErroDeExpressao('validacao', 'argumentos', x.p);
          _conferir(x, escopo, true);
        } else {
          _conferir(x, escopo);
        }
      }
  }
}

/// Expressão já validada, pronta para avaliar quantas vezes for preciso.
class Expressao {
  Expressao._(this.texto, this._no, this._limites);

  final String texto;
  final _No _no;
  final Limites _limites;

  /// Avalia sobre o dado da porta (`valor`) e as variáveis globais. Erro de execução sai como [ErroDeExpressao].
  Object? avaliar({Object? valor, Map<String, Object?> variaveis = const {}, Limites? limites}) =>
      _Avaliador(valor, variaveis, limites ?? _limites).avaliar(_no, const {});
}

/// Valida e prepara a expressão; erro de validação sai como [ErroDeExpressao].
Expressao compilar(String texto, [Limites limites = limitesPadrao]) {
  final no = _Parser(_lexer(texto)).tudo();
  if (_profundidade(no) > limites.profundidade) throw ErroDeExpressao('validacao', 'profundidade', no.p);
  _conferir(no, const {});
  return Expressao._(texto, no, limites);
}

/// Erro de validação da expressão, ou `null` quando ela é válida.
ErroDeExpressao? validar(String texto, [Limites limites = limitesPadrao]) {
  try {
    compilar(texto, limites);
    return null;
  } on ErroDeExpressao catch (e) {
    return e;
  }
}

// -----------------------------------------------------------------------------------------------------------------
// Avaliação

/// Número em texto como o JavaScript, sem notação exponencial e sem `.0` em inteiros.
String numeroEmTexto(num valor) {
  final n = valor.toDouble();
  if (n == 0) return '0';
  if (n == n.truncateToDouble() && n.abs() < 1e21) return n.toStringAsFixed(0);
  final s = n.toString();
  if (!s.contains('e')) return s;
  final partes = s.split('e');
  final m = partes[0];
  final neg = m.startsWith('-');
  final mantissa = (neg ? m.substring(1) : m).split('.');
  final inteiro = mantissa[0];
  final fracao = mantissa.length > 1 && mantissa[1] != '0' ? mantissa[1] : '';
  final digitos = inteiro + fracao;
  final ponto = inteiro.length + int.parse(partes[1].replaceFirst('+', ''));
  final String r;
  if (ponto <= 0) {
    r = '0.${'0' * -ponto}$digitos';
  } else if (ponto >= digitos.length) {
    r = digitos + '0' * (ponto - digitos.length);
  } else {
    r = '${digitos.substring(0, ponto)}.${digitos.substring(ponto)}';
  }
  return (neg ? '-' : '') + r;
}

/// Casas fixas com meia unidade para cima sobre o valor binário exato, como o `toFixed` do JavaScript e o
/// `BigDecimal` `HALF_UP` do Java.
String _fixo(double n, int casas) {
  final s = n.toStringAsFixed(casas);
  return RegExp(r'^-0(\.0+)?$').hasMatch(s) ? s.substring(1) : s;
}

class _Avaliador {
  _Avaliador(this.valor, this.variaveis, this.limites);

  final Object? valor;
  final Map<String, Object?> variaveis;
  final Limites limites;
  var ops = 0;

  void passo() {
    if (++ops > limites.operacoes) _execucao('limite-operacoes');
  }

  List<Object?> lista(Object? v, int p) {
    if (v is! List) _execucao('tipo', p);
    if (v.length > limites.lista) _execucao('limite-lista', p);
    return v;
  }

  double numero(Object? v, int p) => v is num ? v.toDouble() : _execucao('tipo', p);
  String texto(Object? v, int p) => v is String ? v : _execucao('tipo', p);
  bool booleano(Object? v, int p) => v is bool ? v : _execucao('tipo', p);
  double finito(double n, int p) => n.isFinite ? n : _execucao('numero-invalido', p);

  /// Campo próprio de um mapa; ausente ou proibido é `nulo`.
  static Object? campo(Object? alvo, String nome) => alvo is Map && !_proibida(nome) ? alvo[nome] : null;

  Object? avaliar(_No no, Map<String, Object?> locais) {
    passo();
    switch (no) {
      case _Lit(:final v):
        return v;
      case _Grupo(:final a):
        return avaliar(a, locais);
      case _Nome(:final nome):
        if (locais.containsKey(nome)) return locais[nome];
        return nome == 'valor' ? valor : variaveis;
      case _Lista(:final itens):
        if (itens.length > limites.lista) _execucao('limite-lista', no.p);
        return [for (final x in itens) avaliar(x, locais)];
      case _Campo(:final alvo, :final nome):
        return campo(avaliar(alvo, locais), nome);
      case _Indice(:final alvo, :final indice):
        final a = avaliar(alvo, locais);
        final i = avaliar(indice, locais);
        if (a is List && i is num && i == i.truncateToDouble() && i >= 0 && i < a.length) return a[i.toInt()];
        if (a is Map && i is String) return campo(a, i);
        return null;
      case _Un(:final op, :final a):
        final v = avaliar(a, locais);
        return op == '-' ? -numero(v, no.p) : !booleano(v, no.p);
      case _Bin():
        return binario(no, locais);
      case _Pred():
        _execucao('tipo', no.p);
      case _Chamada():
        return chamada(no, locais);
    }
  }

  Object? binario(_Bin no, Map<String, Object?> locais) {
    final p = no.p;
    if (no.op == 'e' || no.op == 'ou') {
      final a = booleano(avaliar(no.a, locais), p);
      if (no.op == 'e' ? !a : a) return a;
      return booleano(avaliar(no.b, locais), p);
    }
    final a = avaliar(no.a, locais);
    final b = avaliar(no.b, locais);
    switch (no.op) {
      case '==' || '!=':
        if (a is List || a is Map || b is List || b is Map) _execucao('tipo', p);
        // Números se comparam pelo valor (1 == 1.0); tipos diferentes nunca são iguais.
        final igual = switch ((a, b)) {
          (num x, num y) => x.toDouble() == y.toDouble(),
          (String x, String y) => x == y,
          (bool x, bool y) => x == y,
          (null, null) => true,
          _ => false,
        };
        return no.op == '==' ? igual : !igual;
      case '<' || '<=' || '>' || '>=':
        final int c;
        if (a is num && b is num) {
          c = a.toDouble().compareTo(b.toDouble());
        } else if (a is String && b is String) {
          c = a.compareTo(b);
        } else {
          _execucao('tipo', p);
        }
        return switch (no.op) { '<' => c < 0, '<=' => c <= 0, '>' => c > 0, _ => c >= 0 };
      case '+':
        if (a is String && b is String) return a + b;
        return finito(numero(a, p) + numero(b, p), p);
      case '-':
        return finito(numero(a, p) - numero(b, p), p);
      case '*':
        return finito(numero(a, p) * numero(b, p), p);
      default:
        final x = numero(a, p);
        final y = numero(b, p);
        if (y == 0) _execucao('divisao-por-zero', p);
        return finito(no.op == '/' ? x / y : x.remainder(y), p);
    }
  }

  Object? chamada(_Chamada no, Map<String, Object?> locais) {
    final p = no.p;
    if (no.nome == 'se') {
      final c = booleano(avaliar(no.args[0], locais), p);
      return avaliar(no.args[c ? 1 : 2], locais);
    }
    if (_comPredicado.contains(no.nome)) {
      final l = lista(avaliar(no.args[0], locais), p);
      final pred = no.args[1] as _Pred;
      Object? aplicar(Object? x) {
        passo();
        return avaliar(pred.corpo, {...locais, pred.param: x});
      }

      switch (no.nome) {
        case 'mapear':
          return [for (final x in l) aplicar(x)];
        case 'filtrar':
          return [for (final x in l) if (booleano(aplicar(x), p)) x];
        case 'algum':
          for (final x in l) {
            if (booleano(aplicar(x), p)) return true;
          }
          return false;
        default:
          for (final x in l) {
            if (!booleano(aplicar(x), p)) return false;
          }
          return true;
      }
    }
    final args = [for (final x in no.args) avaliar(x, locais)];
    final a = args.isNotEmpty ? args[0] : null;
    final b = args.length > 1 ? args[1] : null;
    switch (no.nome) {
      case 'maiusculas':
        return texto(a, p).toUpperCase();
      case 'minusculas':
        return texto(a, p).toLowerCase();
      case 'contem':
        return texto(a, p).contains(texto(b, p));
      case 'tamanho':
        return a is String ? a.length : lista(a, p).length;
      case 'texto':
        if (a == null) return '';
        if (a is bool) return a ? 'verdadeiro' : 'falso';
        if (a is String) return a;
        return numeroEmTexto(numero(a, p));
      case 'formatar':
        return _fixo(numero(a, p), casas(b, p));
      case 'arredondar':
        final r = double.parse(_fixo(numero(a, p), args.length > 1 ? casas(b, p) : 0));
        return r == 0 ? 0.0 : r;
      case 'abs':
        return numero(a, p).abs();
      case 'min':
        final x = numero(a, p), y = numero(b, p);
        return x <= y ? x : y;
      case 'max':
        final x = numero(a, p), y = numero(b, p);
        return x >= y ? x : y;
      case 'numero':
        final t = texto(a, p).trim();
        return RegExp(r'^-?\d+(\.\d+)?$').hasMatch(t) ? double.parse(t) : null;
      case 'somar' || 'media':
        final l = lista(a, p);
        var soma = 0.0;
        for (final x in l) {
          passo();
          soma += numero(x, p);
        }
        if (no.nome == 'somar') return finito(soma, p);
        return l.isEmpty ? null : finito(soma / l.length, p);
      case 'contar':
        return lista(a, p).length;
      case 'primeiro':
        final l = lista(a, p);
        return l.isEmpty ? null : l.first;
      case 'ultimo':
        final l = lista(a, p);
        return l.isEmpty ? null : l.last;
      case 'hoje':
        final d = DateTime.now();
        return '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
      case 'agora':
        return DateTime.fromMillisecondsSinceEpoch(DateTime.now().millisecondsSinceEpoch, isUtc: true).toIso8601String();
      default:
        _execucao('tipo', p);
    }
  }

  int casas(Object? v, int p) {
    final n = numero(v, p);
    if (n != n.truncateToDouble() || n < 0 || n > 10) _execucao('tipo', p);
    return n.toInt();
  }
}
