/// Formato de números (RFC-003, seção 4.1), como no web: `number`, `integer`, `currency`, `percent` (pontos percentuais:
/// 71 é 71%) e `compact`, no idioma do app.
library;

import 'package:intl/intl.dart';

final _moeda = RegExp(r'^[A-Z]{3}$');

/// Valor numérico de uma célula, ou nulo. Aceita número e texto numérico.
num? paraNumero(Object? v) {
  if (v is num) return v.isFinite ? v : null;
  if (v is String && v.trim().isNotEmpty) {
    final n = num.tryParse(v.trim());
    return n != null && n.isFinite ? n : null;
  }
  return null;
}

/// Soma da coluna, ou a primeira linha com [modo] `first`; nulo sem número nenhum.
num? agregar(List<Map<String, dynamic>> linhas, String? campo, [String modo = 'sum']) {
  if (campo == null || linhas.isEmpty) return null;
  if (modo == 'first') return paraNumero(linhas.first[campo]);
  num total = 0;
  var algum = false;
  for (final l in linhas) {
    final n = paraNumero(l[campo]);
    if (n != null) {
      total += n;
      algum = true;
    }
  }
  return algum ? total : null;
}

String _local(String idioma) => idioma.replaceAll('-', '_');

/// O número formatado; sem número, "—".
String formatarNumero(Object? valor, {String? formato, int? casas, String? unidade, String? moeda, required String idioma}) {
  final n = paraNumero(valor);
  if (n == null) return '—';
  final local = _local(idioma);
  final codigo = moeda != null && _moeda.hasMatch(moeda) ? moeda : (unidade != null && _moeda.hasMatch(unidade) ? unidade : null);
  final d = casas != null && casas >= 0 && casas <= 10 ? casas : null;
  NumberFormat f;
  switch (formato) {
    case 'integer':
      f = NumberFormat.decimalPatternDigits(locale: local, decimalDigits: d ?? 0);
    case 'currency':
      f = codigo != null
          ? NumberFormat.currency(locale: local, name: codigo, symbol: NumberFormat.simpleCurrency(locale: local, name: codigo).currencySymbol, decimalDigits: d ?? 2)
          : NumberFormat.decimalPatternDigits(locale: local, decimalDigits: d ?? 2);
    case 'percent':
      // Como no web: sem casas no painel, até uma casa decimal, sem zero à direita (71%, 86,8%).
      f = NumberFormat.decimalPercentPattern(locale: local, decimalDigits: d ?? 1);
      if (d == null) f.minimumFractionDigits = 0;
      return f.format(n / 100);
    case 'compact':
      f = codigo != null
          ? NumberFormat.compactSimpleCurrency(locale: local, name: codigo, decimalDigits: d ?? 1)
          : NumberFormat.compact(locale: local);
      // Como no web: até uma casa (ou as do painel), sem zero à direita.
      f.maximumFractionDigits = d ?? 1;
      f.minimumFractionDigits = d ?? 0;
      f.significantDigitsInUse = false;
    default:
      f = NumberFormat.decimalPatternDigits(locale: local, decimalDigits: d ?? 2);
      f.minimumFractionDigits = 0;
  }
  return f.format(n);
}
