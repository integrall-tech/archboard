/// Formato de números (RFC-003, seção 4.1), como no web: `number`, `integer`, `currency`, `percent` (pontos percentuais:
/// 71 é 71%) e `compact`, no idioma do app.
library;

import 'package:intl/date_symbol_data_local.dart';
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

final _soData = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$');
final _dataEHora = RegExp(r'^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}');
var _datasCarregadas = false;

/// A data de um campo `date` ou `datetime` do contrato de saída, no idioma e no fuso do aparelho, como no web; null
/// quando o tipo é outro ou o valor não é uma data. A data sem hora não muda de dia com o fuso.
String? formatarData(Object? v, {required String? tipo, required String idioma}) {
  if ((tipo != 'date' && tipo != 'datetime') || v is! String) return null;
  final dia = _soData.firstMatch(v);
  if (dia == null && !_dataEHora.hasMatch(v)) return null;
  final d = DateTime.tryParse(v)?.toLocal();
  if (d == null || (dia != null && d.day != int.parse(dia[3]!))) return null;
  if (!_datasCarregadas) {
    initializeDateFormatting();
    _datasCarregadas = true;
  }
  final local = idioma.replaceAll('-', '_');
  final data = DateFormat.yMd(local).format(d);
  return tipo == 'datetime' && dia == null ? '$data, ${DateFormat.jm(local).format(d)}' : data;
}
