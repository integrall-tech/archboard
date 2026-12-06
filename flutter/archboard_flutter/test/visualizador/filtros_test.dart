import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/visualizador/filtros.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Filtros globais e filtro cruzado (tarefa 4.1), com as regras do web.
void main() {
  group('parte pura', () {
    test('options normalizadas; sem options, nulo', () {
      final v = Variable.fromJson({
        'key': 'uf',
        'type': 'string',
        'options': [
          {'value': 'SP', 'label': 'São Paulo'},
          {'value': 1},
          'inválida',
        ],
      });
      expect(opcoesDaVariavel(v), [(valor: 'SP', rotulo: 'São Paulo'), (valor: '1', rotulo: '1')]);
      expect(opcoesDaVariavel(Variable.fromJson({'key': 'x', 'type': 'string'})), isNull);
    });

    test('rótulo da variável no idioma, ou a chave', () {
      final v = Variable.fromJson({
        'key': 'uf',
        'type': 'string',
        'label': {'pt-BR': 'Estado', 'en-US': 'State'},
      });
      expect(rotuloDaVariavel(v, 'en-US'), 'State');
      expect(rotuloDaVariavel(Variable.fromJson({'key': 'uf', 'type': 'string'}), 'pt-BR'), 'uf');
    });

    test('período: presets e os últimos 12 meses; a opção escolhida pelo valor ou pelo intervalo', () {
      final hoje = DateTime(2026, 12, 6);
      final ops = opcoesDePeriodo(hoje, 'pt-BR', Traducao('pt-BR'));
      expect(ops.first, (valor: 'today', rotulo: 'Hoje'));
      expect(ops.where((o) => o.valor == '2026-12').single.rotulo, 'Dezembro de 2026');
      expect(ops.last.valor, '2026-01');
      expect(periodoEscolhido(ops, 'lastMonth', null, hoje), 'lastMonth');
      expect(periodoEscolhido(ops, {'x': 1}, {'inicio': '2026-11-01', 'fim': '2026-11-30'}, hoje), 'lastMonth');
      expect(periodoEscolhido(ops, null, {'inicio': '2020-01-02', 'fim': '2020-01-03'}, hoje), isNull);
    });
  });

  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Map<String, Object?> widget(String id, String tipo, String dataset, Map<String, Object?> params, Map<String, String> ligacao,
          {int x = 0, List<Map<String, String>>? interactions}) =>
      {
        'id': id,
        'type': tipo,
        'typeVersion': 1,
        'placement': {
          'lg': {'x': x, 'y': 0, 'w': 12, 'h': 14},
        },
        'data': {'dataset': dataset, 'params': params, 'mapping': ligacao},
        'interactions': ?interactions,
      };

  final publicacao = {
    'id': 'r1',
    'dashboardId': 'd1',
    'number': 1,
    'datasets': ['vendas.total', 'vendas.porVendedor'],
    'document': {
      'schemaVersion': 1,
      'name': 'Comercial',
      'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
      'variables': [
        {'key': 'periodo', 'type': 'dateRange', 'default': 'thisMonth', 'label': 'Período'},
        {'key': 'vendedor', 'type': 'string'},
      ],
      'filters': [
        {'id': 'f-periodo', 'variable': 'periodo', 'targets': <String>[]},
      ],
      'widgets': [
        widget('total', 'kpi-card', 'vendas.total', {'periodo': '{{periodo}}', 'vendedor': '{{vendedor}}'},
            {'value': 'total'}),
        widget('ranking', 'ranking', 'vendas.porVendedor', {'regiao': 'Sul'}, {'category': 'vendedor', 'value': 'total'},
            x: 12, interactions: [
              {'event': 'select', 'variable': 'vendedor'},
            ]),
      ],
    },
  };

  ({ArchBoardApi api, List<Map<String, dynamic>> pedidos}) servidor() {
    final pedidos = <Map<String, dynamic>>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api/v1/archboard',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        if (r.url.path.endsWith('/settings/viewer')) return json({});
        if (r.url.path.contains('/releases')) return json(publicacao);
        pedidos.add(jsonDecode(r.body) as Map<String, dynamic>);
        return json({
          'fields': [
            {'field': 'vendedor', 'type': 'string'},
            {'field': 'total', 'type': 'number'},
          ],
          'rows': [
            {'vendedor': 'Ana', 'total': 300},
            {'vendedor': 'Bia', 'total': 100},
          ],
        });
      }),
    );
    return (api: api, pedidos: pedidos);
  }

  Future<void> abrir(WidgetTester tester, ArchBoardApi api) async {
    tester.view.physicalSize = const Size(1300, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1'))));
    await tester.pumpAndSettle();
  }

  List<String> datasets(List<Map<String, dynamic>> pedidos) => [for (final p in pedidos) p['dataset'] as String];

  testWidgets('mudar o período no filtro recarrega só os widgets ligados a ele', (tester) async {
    final s = servidor();
    await abrir(tester, s.api);
    expect(datasets(s.pedidos)..sort(), ['vendas.porVendedor', 'vendas.total']);
    expect(find.text('Período'), findsOneWidget);
    expect(find.text('Este mês'), findsOneWidget);

    s.pedidos.clear();
    await tester.tap(find.byKey(const Key('filter-f-periodo')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Mês passado').last);
    await tester.pumpAndSettle();

    expect(datasets(s.pedidos), ['vendas.total']);
    final hoje = DateTime.now();
    final inicio = DateTime(hoje.year, hoje.month - 1, 1);
    expect(s.pedidos.single['params']['periodo']['inicio'],
        '${inicio.year}-${inicio.month.toString().padLeft(2, '0')}-01');
  });

  testWidgets('tocar no ranking filtra os outros pela variável ligada; tocar de novo limpa', (tester) async {
    final s = servidor();
    await abrir(tester, s.api);
    s.pedidos.clear();

    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(datasets(s.pedidos), ['vendas.total']);
    expect(s.pedidos.single['params']['vendedor'], 'Ana');

    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(s.pedidos.where((p) => p['params']['vendedor'] == 'Ana'), hasLength(1));
  });
}
