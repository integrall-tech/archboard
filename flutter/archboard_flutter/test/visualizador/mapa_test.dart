import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/mapa.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Mapa coroplético (tarefa 3.6), com as regras do `Choropleth.tsx` e do `uf.ts` do web.
void main() {
  group('regras', () {
    test('código da região: sigla ou código de UF; sete dígitos para município', () {
      expect(codigoDaRegiao('pr', 'uf'), '41');
      expect(codigoDaRegiao(' 35 ', 'uf'), '35');
      expect(codigoDaRegiao('XX', 'uf'), isNull);
      expect(codigoDaRegiao(4115200, 'municipio'), '4115200');
      expect(codigoDaRegiao('41', 'municipio'), isNull);
      expect(nomeDaUf('41'), 'Paraná');
    });

    test('linhas da mesma região somam; região ou valor inválido fica de fora', () {
      final r = regioesDoMapa([
        {'uf': 'PR', 'total': 10},
        {'uf': '41', 'total': '5'},
        {'uf': 'SP', 'total': 3},
        {'uf': 'ZZ', 'total': 1},
        {'uf': 'SC', 'total': 'x'},
      ], 'uf', 'total', 'uf');
      expect([for (final x in r) '${x.codigo}:${x.origem}:${x.valor}'], ['41:PR:15', '35:SP:3']);
    });

    test('o recorte embutido tem as 27 UFs, na proporção, dentro da área', () {
      final recorte = RecorteDoMapa.doGeoJson(jsonDecode(File('assets/br-uf.json').readAsStringSync()));
      final caminhos = recorte.caminhos(const Size(400, 300));
      expect(caminhos.keys.toSet(), {for (final u in ufs) u.codigo});
      final tudo = caminhos.values.map((p) => p.getBounds()).reduce((a, b) => a.expandToInclude(b));
      expect(tudo.left, greaterThanOrEqualTo(-0.01));
      expect(tudo.right, lessThanOrEqualTo(400.01));
      // O Brasil é quase tão alto quanto largo: ocupa a altura toda e fica centrado na largura.
      expect(tudo.height, closeTo(300, 0.5));
      expect(tudo.center.dx, closeTo(200, 1));
    });

    test('a cópia do asset é idêntica à do pacote React (ADR-021, adendo)', () {
      expect(File('assets/br-uf.json').readAsBytesSync(),
          File('../../web/archboard-react/src/widgets/mapa/br-uf.json').readAsBytesSync());
    });
  });

  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Future<List<Map<String, dynamic>>> abrir(WidgetTester tester, Map<String, Object?> props,
      {Map<String, Object?> geojson = const {}, List<Map<String, Object?>> linhas = const []}) async {
    final params = <Map<String, dynamic>>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
        if (r.url.path.contains('/releases')) {
          return json({
            'id': 'r1',
            'dashboardId': 'd1',
            'number': 1,
            'datasets': ['vendas.uf'],
            'document': {
              'schemaVersion': 1,
              'name': 'Mapa',
              'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
              'variables': [
                {'key': 'uf', 'type': 'string'},
              ],
              'widgets': [
                {
                  'id': 'm',
                  'type': 'choropleth-br',
                  'typeVersion': 1,
                  'placement': {
                    'lg': {'x': 0, 'y': 0, 'w': 24, 'h': 30},
                  },
                  'props': props,
                  'data': {
                    'dataset': 'vendas.uf',
                    'mapping': {'region': 'uf', 'value': 'total'},
                  },
                  'interactions': [
                    {'event': 'select', 'variable': 'uf'},
                  ],
                },
                // Filtrado pela UF escolhida no mapa (filtro cruzado).
                {
                  'id': 'k',
                  'type': 'kpi-card',
                  'typeVersion': 1,
                  'placement': {
                    'lg': {'x': 0, 'y': 30, 'w': 6, 'h': 6},
                  },
                  'props': {'title': 'Total'},
                  'data': {
                    'dataset': 'vendas.uf',
                    'params': {'uf': '{{uf}}'},
                    'mapping': {'value': 'total'},
                  },
                },
              ],
            },
          });
        }
        params.add(Map<String, dynamic>.from(((jsonDecode(r.body) as Map)['params'] as Map?) ?? const {}));
        return json({
          'fields': [
            {'field': 'uf'},
            {'field': 'total', 'type': 'number', 'unit': 'BRL'},
          ],
          'rows': linhas,
        });
      }),
    );
    // O asset é lido por E/S de verdade: carregado antes, fora do relógio falso do teste.
    await tester.runAsync(recorteDasUfs);
    tester.view.physicalSize = const Size(900, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1', geojson: geojson))));
    await tester.pumpAndSettle();
    return params;
  }

  const vendas = [
    {'uf': 'PR', 'total': 744894},
    {'uf': 'SC', 'total': 213000},
    {'uf': 'SP', 'total': 180400},
  ];

  /// Um ponto dentro da região, na área do mapa desenhado.
  Future<Offset> pontoEm(WidgetTester tester, String codigo) async {
    final area = tester.getRect(find.byKey(const ValueKey('map-canvas')));
    final recorte = await tester.runAsync(recorteDasUfs);
    final caminho = recorte!.caminhos(area.size)[codigo]!;
    final b = caminho.getBounds();
    for (var i = 1; i < 20; i++) {
      for (var j = 1; j < 20; j++) {
        final p = Offset(b.left + b.width * i / 20, b.top + b.height * j / 20);
        if (caminho.contains(p)) return area.topLeft + p;
      }
    }
    fail('sem ponto dentro de $codigo');
  }

  testWidgets('por UF: recorte embutido, legenda, crédito e resumo; o toque mostra a região e grava a variável',
      (tester) async {
    final params = await abrir(tester, {'title': 'Vendas por UF', 'format': 'currency', 'decimals': 0}, linhas: vendas);
    expect(find.byKey(const ValueKey('map-canvas')), findsOneWidget);
    expect(find.text('Fonte: IBGE'), findsOneWidget);
    expect(find.byKey(const ValueKey('map-legend')), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('Vendas por UF')), findsOneWidget);
    expect(params.where((p) => p['uf'] == 'PR'), isEmpty);

    await tester.tapAt(await pontoEm(tester, '41'));
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(find.byKey(const ValueKey('map-tooltip'))).data, startsWith('Paraná: '));
    expect(params.last['uf'], 'PR');
    // O mapa não recarrega: a dica continua.
    expect(find.byKey(const ValueKey('map-tooltip')), findsOneWidget);
  });

  testWidgets('legenda desligada pela propriedade', (tester) async {
    await abrir(tester, {'legend': 'false'}, linhas: vendas);
    expect(find.byKey(const ValueKey('map-legend')), findsNothing);
    expect(find.text('Fonte: IBGE'), findsOneWidget);
  });

  testWidgets('por município: sem o GeoJSON do app, o aviso; com ele, o mapa', (tester) async {
    await abrir(tester, {'level': 'municipio'}, linhas: const [
      {'uf': '4115200', 'total': 10},
    ]);
    expect(find.byKey(const ValueKey('map-no-geojson')), findsOneWidget);
    expect(find.byKey(const ValueKey('map-canvas')), findsNothing);

    await abrir(tester, {'level': 'municipio'}, linhas: const [
      {'uf': '4115200', 'total': 10},
    ], geojson: {
      'br-municipios': {
        'type': 'FeatureCollection',
        'features': [
          {
            'type': 'Feature',
            'properties': {'codarea': '4115200'},
            'geometry': {
              'type': 'Polygon',
              'coordinates': [
                [
                  [-52, -23],
                  [-51, -23],
                  [-51, -24],
                  [-52, -24],
                  [-52, -23],
                ],
              ],
            },
          },
        ],
      },
    });
    expect(find.byKey(const ValueKey('map-no-geojson')), findsNothing);
    final area = tester.getRect(find.byKey(const ValueKey('map-canvas')));
    await tester.tapAt(area.center);
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(find.byKey(const ValueKey('map-tooltip'))).data, startsWith('4115200: '));
  });
}
