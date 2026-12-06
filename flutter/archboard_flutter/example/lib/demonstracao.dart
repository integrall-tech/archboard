// O servidor de demonstração do exemplo: responde, dentro do app, a publicação e os dados de um painel fictício
// ("Distribuidora Aurora", sem dado real). Serve para ver o visualizador sem um servidor do ArchBoard.
import 'dart:convert';
import 'dart:math' as math;

import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

http.Response _json(Object corpo) =>
    http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

Map<String, Object?> _w(String id, String tipo, Map<String, Object?> lg, Map<String, Object?> xs,
        {String? dataset, Map<String, String>? ligacao, Map<String, Object?> props = const {}, List<Object?>? interactions}) =>
    {
      'id': id,
      'type': tipo,
      'typeVersion': 1,
      'placement': {'lg': lg, 'xs': xs},
      if (dataset != null)
        'data': {
          'dataset': dataset,
          'params': {'periodo': '{{periodo}}', 'vendedor': '{{vendedor}}'},
          'mapping': ?ligacao,
        },
      'props': props,
      'interactions': ?interactions,
    };

Map<String, Object?> _g(int x, int y, int w, int h) => {'x': x, 'y': y, 'w': w, 'h': h};

/// A publicação do painel de demonstração: KPIs, gráfico do mês, meta, ranking com filtro cruzado e o filtro de período.
final publicacaoDeDemonstracao = <String, Object?>{
  'id': 'demo',
  'dashboardId': 'demo',
  'number': 1,
  'datasets': ['demo.resumo', 'demo.porDia', 'demo.porVendedor'],
  'document': {
    'schemaVersion': 1,
    'name': 'Comercial — Distribuidora Aurora',
    'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
    'variables': [
      {'key': 'periodo', 'type': 'dateRange', 'default': 'thisMonth', 'label': {'pt-BR': 'Período', 'en-US': 'Period', 'es': 'Período'}},
      {'key': 'vendedor', 'type': 'string'},
    ],
    'filters': [
      {'id': 'periodo', 'variable': 'periodo', 'targets': <String>[]},
    ],
    'widgets': [
      _w('faturamento', 'kpi-card', _g(0, 0, 6, 6), _g(0, 0, 12, 6),
          dataset: 'demo.resumo',
          ligacao: {'value': 'faturamento', 'compare': 'anterior'},
          props: {'title': {'pt-BR': 'Faturamento', 'en-US': 'Revenue', 'es': 'Facturación'}, 'format': 'currency', 'decimals': 0}),
      _w('pedidos', 'counter', _g(6, 0, 6, 6), _g(12, 0, 12, 6),
          dataset: 'demo.resumo',
          ligacao: {'value': 'pedidos'},
          props: {'title': {'pt-BR': 'Pedidos', 'en-US': 'Orders', 'es': 'Pedidos'}}),
      _w('meta', 'gauge', _g(12, 0, 6, 12), _g(0, 6, 12, 12),
          dataset: 'demo.resumo',
          ligacao: {'value': 'faturamento', 'target': 'meta'},
          props: {'title': {'pt-BR': 'Meta do período', 'en-US': 'Period target', 'es': 'Meta del período'}, 'format': 'currency', 'decimals': 0}),
      _w('positivacao', 'ring-progress', _g(18, 0, 6, 12), _g(12, 6, 12, 12),
          dataset: 'demo.resumo',
          ligacao: {'value': 'positivados', 'target': 'carteira'},
          props: {'title': {'pt-BR': 'Positivação', 'en-US': 'Active customers', 'es': 'Positivación'}}),
      _w('dias', 'column', _g(0, 6, 12, 14), _g(0, 18, 24, 14),
          dataset: 'demo.porDia',
          ligacao: {'category': 'dia', 'value': 'faturamento'},
          props: {'title': {'pt-BR': 'Faturamento por dia', 'en-US': 'Revenue by day', 'es': 'Facturación por día'}, 'format': 'currency'}),
      _w('vendedores', 'ranking', _g(12, 12, 12, 14), _g(0, 32, 24, 14),
          dataset: 'demo.porVendedor',
          ligacao: {'category': 'vendedor', 'value': 'faturamento'},
          props: {'title': {'pt-BR': 'Vendedores (toque para filtrar)', 'en-US': 'Sales reps (tap to filter)', 'es': 'Vendedores (toque para filtrar)'}, 'format': 'currency', 'decimals': 0},
          interactions: [
            {'event': 'select', 'variable': 'vendedor'},
          ]),
    ],
  },
};

const _vendedores = ['Ana Ribeiro', 'Bruno Costa', 'Carla Nunes', 'Diego Prado', 'Elisa Moura'];

/// Números fictícios e estáveis para o mesmo período e vendedor.
Map<String, Object?> _dados(String dataset, Map<String, dynamic> params) {
  final periodo = params['periodo'] is Map ? params['periodo'] as Map : const {};
  final vendedor = params['vendedor'] is String ? params['vendedor'] as String : null;
  final semente = '${periodo['inicio']}${periodo['fim']}${vendedor ?? ''}'.hashCode;
  final r = math.Random(semente);
  final fator = vendedor == null ? 1.0 : 0.2;
  switch (dataset) {
    case 'demo.resumo':
      final faturamento = (380000 + r.nextInt(120000)) * fator;
      return {
        'fields': [
          {'field': 'faturamento', 'type': 'number', 'unit': 'BRL'},
          {'field': 'anterior', 'type': 'number', 'unit': 'BRL'},
          {'field': 'meta', 'type': 'number', 'unit': 'BRL'},
          {'field': 'pedidos', 'type': 'number'},
          {'field': 'positivados', 'type': 'number'},
          {'field': 'carteira', 'type': 'number'},
        ],
        'rows': [
          {
            'faturamento': faturamento.round(),
            'anterior': (faturamento * (0.85 + r.nextDouble() * 0.3)).round(),
            'meta': (450000 * fator).round(),
            'pedidos': (620 * fator).round() + r.nextInt(80),
            'positivados': (310 * fator).round() + r.nextInt(40),
            'carteira': (480 * fator).round(),
          },
        ],
      };
    case 'demo.porDia':
      return {
        'fields': [
          {'field': 'dia', 'type': 'string'},
          {'field': 'faturamento', 'type': 'number', 'unit': 'BRL'},
        ],
        'rows': [
          for (var d = 1; d <= 12; d++) {'dia': '$d', 'faturamento': ((15000 + r.nextInt(25000)) * fator).round()},
        ],
      };
    default:
      return {
        'fields': [
          {'field': 'vendedor', 'type': 'string'},
          {'field': 'faturamento', 'type': 'number', 'unit': 'BRL'},
        ],
        'rows': [
          for (final v in _vendedores)
            if (vendedor == null || v == vendedor) {'vendedor': v, 'faturamento': 40000 + r.nextInt(90000)},
        ],
      };
  }
}

/// O cliente HTTP da demonstração: tudo responde aqui, nada sai do aparelho.
http.Client clienteDeDemonstracao() => MockClient((r) async {
      await Future<void>.delayed(const Duration(milliseconds: 250));
      final caminho = r.url.path;
      if (caminho.endsWith('/settings/viewer')) return _json({'mobile.offline-cache': true});
      if (caminho.contains('/releases')) return _json(publicacaoDeDemonstracao);
      final pedido = jsonDecode(r.body) as Map<String, dynamic>;
      return _json(_dados(pedido['dataset'] as String, Map<String, dynamic>.from(pedido['params'] as Map? ?? const {})));
    });
