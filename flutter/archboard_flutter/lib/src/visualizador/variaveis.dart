/// Variáveis globais e parâmetros `{{chave}}` (RFC-003, seção 2; RFC-004, seção 1.1), como no visualizador web.
library;

import 'package:clock/clock.dart';

import '../modelo/painel.g.dart';
import 'periodo.dart';

final _inteiro = RegExp(r'^\{\{\s*([A-Za-z_][A-Za-z0-9_.]*)\s*\}\}$');
final _embutido = RegExp(r'\{\{\s*([A-Za-z_][A-Za-z0-9_.]*)\s*\}\}');

/// Marca de "sem valor": o parâmetro sai da chamada, e o servidor aplica o "obrigatório".
const Object _omitir = Object();

Object? _procurar(Map<String, Object?> valores, String chave) {
  if (valores.containsKey(chave)) return valores[chave];
  // Caminho: {{periodo.inicio}}.
  Object? atual = valores;
  for (final parte in chave.split('.')) {
    if (atual is! Map || !atual.containsKey(parte)) return null;
    atual = atual[parte];
  }
  return atual;
}

String _comoTexto(Object? v) => v == null ? '' : (v is Map || v is List ? _json(v) : '$v');

String _json(Object? v) {
  if (v is Map) return '{${v.entries.map((e) => '"${e.key}":${_json(e.value)}').join(',')}}';
  if (v is List) return '[${v.map(_json).join(',')}]';
  if (v is String) return '"${v.replaceAll('"', r'\"')}"';
  return '$v';
}

/// Texto com `{{chave}}` preenchido (títulos, conteúdo).
String interpolar(String texto, Map<String, Object?> valores) =>
    texto.replaceAllMapped(_embutido, (m) => _comoTexto(_procurar(valores, m[1]!)));

Object? _resolver(Object? valor, Map<String, Object?> valores) {
  if (valor is String) {
    final inteiro = _inteiro.firstMatch(valor);
    if (inteiro != null) return _procurar(valores, inteiro[1]!) ?? _omitir;
    return valor.contains('{{') ? interpolar(valor, valores) : valor;
  }
  if (valor is List) return [for (final v in valor) _resolver(v, valores)].where((v) => !identical(v, _omitir)).toList();
  if (valor is Map) {
    final saida = <String, Object?>{};
    valor.forEach((k, v) {
      final r = _resolver(v, valores);
      if (!identical(r, _omitir)) saida['$k'] = r;
    });
    return saida;
  }
  return valor;
}

/// Parâmetros do widget com as variáveis resolvidas.
Map<String, Object?> resolverParametros(Map<String, dynamic>? params, Map<String, Object?> valores) =>
    params == null ? {} : Map<String, Object?>.from(_resolver(params, valores) as Map);

/// Valor convertido pelo tipo da variável; nulo quando não se encaixa.
Object? normalizarValor(Variable? variavel, Object? valor, DateTime agora) {
  if (valor == null) return null;
  switch (variavel?.type) {
    case 'dateRange':
      return paraPeriodo(valor, agora);
    case 'date':
      return paraData(valor, agora);
    case 'number':
      if (valor is num) return valor;
      return valor is String && valor.trim().isNotEmpty ? num.tryParse(valor) : null;
    case 'boolean':
      if (valor is bool) return valor;
      return valor == 'true' ? true : (valor == 'false' ? false : null);
    case 'list':
      return valor is List ? valor : [valor];
    case 'string':
      return valor is String ? valor : '$valor';
    default:
      return valor;
  }
}

/// Valores das variáveis: escolha do usuário nos controles, valores do app e padrão do painel, nessa ordem. Valor que
/// não se encaixa no tipo cai para a próxima origem. Chave que o painel não declara, vinda do app ou do controle, vale
/// como está.
Map<String, Object?> resolverValores(List<Variable>? variaveis,
    {Map<String, Object?> controle = const {}, Map<String, Object?> doApp = const {}, DateTime? agora}) {
  final momento = agora ?? clock.now();
  final declaradas = {for (final v in variaveis ?? const <Variable>[]) v.key: v};
  final chaves = {...declaradas.keys, ...controle.keys, ...doApp.keys};
  final saida = <String, Object?>{};
  for (final chave in chaves) {
    final variavel = declaradas[chave];
    for (final candidato in [controle[chave], doApp[chave], variavel?.defaultValue]) {
      final v = normalizarValor(variavel, candidato, momento);
      if (v != null) {
        saida[chave] = v;
        break;
      }
    }
  }
  return saida;
}
