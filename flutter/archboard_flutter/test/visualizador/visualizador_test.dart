import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// O `ArchBoardViewer` (tarefas 2.1, 2.2, 2.4, 2.5, 3.1, 3.7 e 5.3) contra um servidor falso.
void main() {
  http.Response json(Object corpo, [int status = 200]) => http.Response.bytes(utf8.encode(jsonEncode(corpo)), status,
      headers: {'content-type': status >= 400 ? 'application/problem+json' : 'application/json'});

  Map<String, Object?> kpi(String id, {String type = 'kpi-card', Map<String, Object?>? lg, Map<String, Object?>? xs}) => {
        'id': id,
        'type': type,
        'typeVersion': 1,
        'placement': {'lg': lg ?? {'x': 0, 'y': 0, 'w': 12, 'h': 6}, 'xs': ?xs},
        'data': {
          'dataset': 'vendas.total',
          'params': {'periodo': '{{periodo}}'},
          'mapping': {'value': 'total', 'compare': 'anterior'},
        },
        'props': {'title': 'Faturamento', 'format': 'currency', 'decimals': 0},
      };

  Map<String, Object?> publicacao(List<Object?> widgets, {int schemaVersion = 1, String mode = 'grid', int? refresh}) => {
        'id': 'r1',
        'dashboardId': 'd1',
        'number': 2,
        'datasets': ['vendas.total'],
        'document': {
          'schemaVersion': schemaVersion,
          'name': 'Comercial',
          'layout': {'mode': mode, 'columns': 24, 'rowHeight': 16, 'gap': 8},
          'variables': [
            {'key': 'periodo', 'type': 'dateRange', 'default': 'thisMonth'},
          ],
          'refresh': ?(refresh == null ? null : {'intervalSeconds': refresh}),
          'widgets': widgets,
        },
      };

  /// Servidor falso: publicação, configuração e dados; conta os pedidos de dados.
  ({ArchBoardApi api, List<Map<String, dynamic>> pedidos}) servidor(Map<String, Object?> pub,
      {Map<String, Object?> configuracao = const {}, http.Response Function(int n)? dados, bool Function()? semRede}) {
    final pedidos = <Map<String, dynamic>>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api/v1/archboard',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        final caminho = r.url.path;
        if (caminho.endsWith('/settings/viewer')) return json(configuracao);
        if (caminho.contains('/releases')) return json(pub);
        if (semRede?.call() ?? false) throw http.ClientException('sem rede');
        pedidos.add(jsonDecode(r.body) as Map<String, dynamic>);
        return dados?.call(pedidos.length) ??
            json({
              'fields': [
                {'field': 'total', 'type': 'number', 'unit': 'BRL'},
                {'field': 'anterior', 'type': 'number', 'unit': 'BRL'},
              ],
              'rows': [
                {'total': 1100, 'anterior': 1000},
              ],
            });
      }),
    );
    return (api: api, pedidos: pedidos);
  }

  Future<void> abrir(WidgetTester tester, ArchBoardApi api, {Size tamanho = const Size(1300, 900), String? slot}) async {
    tester.view.physicalSize = tamanho;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(body: ArchBoardViewer(api: api, releaseId: slot == null ? 'r1' : null, slot: slot)),
    ));
    await tester.pumpAndSettle();
  }

  testWidgets('cartão de KPI com valor, variação e uma chamada por dataset e parâmetros', (tester) async {
    final s = servidor(publicacao([kpi('a'), kpi('b', lg: {'x': 12, 'y': 0, 'w': 12, 'h': 6})]));
    await abrir(tester, s.api);

    expect(find.text('Faturamento'), findsNWidgets(2));
    expect(find.textContaining('1.100'), findsNWidgets(2));
    expect(find.text('▲ 10,0%'), findsNWidgets(2));
    // Os dois widgets pedem o mesmo dataset com os mesmos parâmetros: uma chamada só.
    expect(s.pedidos, hasLength(1));
    expect(s.pedidos.single['releaseId'], 'r1');
    expect(s.pedidos.single['params']['periodo'], isA<Map<String, dynamic>>());
  });

  testWidgets('celular em retrato usa o placement do xs', (tester) async {
    final s = servidor(publicacao([
      kpi('a', lg: {'x': 12, 'y': 0, 'w': 12, 'h': 6}, xs: {'x': 0, 'y': 0, 'w': 24, 'h': 6}),
    ]));
    await abrir(tester, s.api, tamanho: const Size(600, 900));
    final celula = tester.getRect(find.byKey(const ValueKey('cell-a')));
    expect(celula.left, 8);
    expect(celula.width, 600 - 16);

    await abrir(tester, s.api, tamanho: const Size(1300, 900));
    expect(tester.getRect(find.byKey(const ValueKey('cell-a'))).left, greaterThan(600));
  });

  testWidgets('widget sem versão nativa: aviso no lugar dele, e os demais aparecem', (tester) async {
    final s = servidor(publicacao([
      kpi('a'),
      {'id': 'f', 'type': 'iframe', 'typeVersion': 1, 'placement': {'lg': {'x': 12, 'y': 0, 'w': 12, 'h': 6}}},
    ]));
    await abrir(tester, s.api);
    expect(find.text('Faturamento'), findsOneWidget);
    expect(find.textContaining('Página incorporada'), findsOneWidget);
  });

  testWidgets('com mobile.unsupported-widget = hide, o widget sem versão nativa some', (tester) async {
    final s = servidor(
        publicacao([
          kpi('a'),
          {'id': 'f', 'type': 'iframe', 'typeVersion': 1, 'placement': {'lg': {'x': 12, 'y': 0, 'w': 12, 'h': 6}}},
        ]),
        configuracao: {'mobile.unsupported-widget': 'hide'});
    await abrir(tester, s.api);
    expect(find.byKey(const ValueKey('cell-f')), findsNothing);
    expect(find.byKey(const ValueKey('cell-a')), findsOneWidget);
  });

  testWidgets('versão de esquema mais nova: aviso de atualização, sem renderizar', (tester) async {
    final s = servidor(publicacao([kpi('a')], schemaVersion: 2));
    await abrir(tester, s.api);
    expect(find.byKey(const ValueKey('viewer-schema')), findsOneWidget);
    expect(find.text('Faturamento'), findsNothing);
    expect(s.pedidos, isEmpty);
  });

  testWidgets('erro de dados com tentar de novo; vazio sem linhas', (tester) async {
    final s = servidor(publicacao([kpi('a')]), dados: (n) {
      if (n == 1) return json({'type': 'about:blank', 'status': 500, 'code': 'data.failed', 'title': 'x'}, 500);
      return json({'fields': <Object>[], 'rows': <Object>[]});
    });
    await abrir(tester, s.api);
    expect(find.text('Não foi possível carregar os dados.'), findsOneWidget);
    await tester.tap(find.text('Tentar de novo'));
    await tester.pumpAndSettle();
    expect(find.text('Sem dados para exibir.'), findsOneWidget);
  });

  testWidgets('publicação pelo slot do app', (tester) async {
    final s = servidor(publicacao([kpi('a')]));
    await abrir(tester, s.api, slot: 'vendax.comercial');
    expect(find.text('Faturamento'), findsOneWidget);
  });

  testWidgets('sem conexão, os últimos dados ficam com a hora; a conexão volta e o aviso some', (tester) async {
    var offline = false;
    final s = servidor(publicacao([kpi('a')], refresh: 60), semRede: () => offline);
    await abrir(tester, s.api);
    expect(find.byKey(const ValueKey('viewer-offline')), findsNothing);

    offline = true;
    await tester.pump(const Duration(seconds: 61));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('viewer-offline')), findsOneWidget);
    expect(find.textContaining('Sem conexão. Dados de'), findsOneWidget);
    expect(find.text('Faturamento'), findsOneWidget);

    offline = false;
    await tester.pump(const Duration(seconds: 61));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('viewer-offline')), findsNothing);
  });
}
