/// Valores de período e de data (RFC-004, seção 1.1), como no visualizador web: os presets são calculados no fuso do
/// aparelho, e o servidor recebe sempre `{inicio, fim}` em datas ISO.
library;

const presetsDePeriodo = ['today', 'yesterday', 'last7Days', 'last30Days', 'thisMonth', 'lastMonth', 'thisYear'];

final _dataIso = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$');
final _mes = RegExp(r'^(\d{4})-(\d{2})$');

String _dois(int n) => n.toString().padLeft(2, '0');

/// Data local em AAAA-MM-DD.
String dataIso(DateTime d) => '${d.year.toString().padLeft(4, '0')}-${_dois(d.month)}-${_dois(d.day)}';

bool _dataValida(String s) {
  final m = _dataIso.firstMatch(s);
  if (m == null) return false;
  final a = int.parse(m[1]!), me = int.parse(m[2]!), d = int.parse(m[3]!);
  final data = DateTime(a, me, d);
  return data.year == a && data.month == me && data.day == d;
}

Map<String, String> intervaloDoMes(int ano, int mes) =>
    {'inicio': dataIso(DateTime(ano, mes, 1)), 'fim': dataIso(DateTime(ano, mes + 1, 0))};

Map<String, String> periodoDoPreset(String preset, DateTime agora) {
  final hoje = DateTime(agora.year, agora.month, agora.day);
  DateTime dias(int n) => DateTime(hoje.year, hoje.month, hoje.day + n);
  return switch (preset) {
    'today' => {'inicio': dataIso(hoje), 'fim': dataIso(hoje)},
    'yesterday' => {'inicio': dataIso(dias(-1)), 'fim': dataIso(dias(-1))},
    'last7Days' => {'inicio': dataIso(dias(-6)), 'fim': dataIso(hoje)},
    'last30Days' => {'inicio': dataIso(dias(-29)), 'fim': dataIso(hoje)},
    'thisMonth' => intervaloDoMes(hoje.year, hoje.month),
    'lastMonth' => hoje.month == 1 ? intervaloDoMes(hoje.year - 1, 12) : intervaloDoMes(hoje.year, hoje.month - 1),
    'thisYear' => {'inicio': '${hoje.year}-01-01', 'fim': '${hoje.year}-12-31'},
    _ => throw ArgumentError.value(preset, 'preset'),
  };
}

/// Objeto `{inicio, fim}`, mês "AAAA-MM" ou preset; o resto é ausente.
Map<String, String>? paraPeriodo(Object? valor, DateTime agora) {
  if (valor is String) {
    if (presetsDePeriodo.contains(valor)) return periodoDoPreset(valor, agora);
    final m = _mes.firstMatch(valor);
    if (m != null) {
      final mes = int.parse(m[2]!);
      if (mes >= 1 && mes <= 12) return intervaloDoMes(int.parse(m[1]!), mes);
    }
    return null;
  }
  if (valor is Map) {
    final inicio = valor['inicio'], fim = valor['fim'];
    if (inicio is String && fim is String && _dataValida(inicio) && _dataValida(fim) && inicio.compareTo(fim) <= 0) {
      return {'inicio': inicio, 'fim': fim};
    }
  }
  return null;
}

/// "AAAA-MM-DD", `today` ou `yesterday`.
String? paraData(Object? valor, DateTime agora) {
  if (valor == 'today') return dataIso(agora);
  if (valor == 'yesterday') return dataIso(DateTime(agora.year, agora.month, agora.day - 1));
  return valor is String && _dataValida(valor) ? valor : null;
}
