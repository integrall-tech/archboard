import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Blueprint no visualizador (tarefas 4.4 e 4.5): o motor recebe os eventos dos widgets e age no painel.
void main() {
  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Map<String, Object?> w(String id, String tipo, String dataset, Map<String, String> ligacao, {int x = 0, int y = 0}) => {
        'id': id,
        'type': tipo,
        'typeVersion': 1,
        'placement': {
          'lg': {'x': x, 'y': y, 'w': 12, 'h': 12},
        },
        'data': {'dataset': dataset, 'mapping': ligacao},
        'props': {'title': id},
      };

  Map<String, Object?> no(String id, String kind, [Map<String, Object?> extra = const {}]) =>
      {'id': id, 'kind': kind, 'x': 0, 'y': 0, ...extra};

  Map<String, Object?> publicacao(List<Map<String, Object?>> nos, List<(String, String)> ligacoes, {String id = 'r1'}) => {
        'id': id,
        'dashboardId': 'd1',
        'number': 1,
        'datasets': ['vendas.porVendedor', 'vendas.total'],
        'document': {
          'schemaVersion': 1,
          'name': 'Comercial',
          'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
          'widgets': [
            w('ranking', 'ranking', 'vendas.porVendedor', {'category': 'vendedor', 'value': 'total'}),
            w('kpi', 'kpi-card', 'vendas.total', {'value': 'total'}, x: 12),
          ],
          'blueprint': {
            'nodes': nos,
            'edges': [
              for (final (de, para) in ligacoes) {'from': de, 'to': para},
            ],
          },
        },
      };

  ({ArchBoardApi api, List<String> pedidos}) servidor(Object Function(String caminho) publicacaoPara,
      {Map<String, Object?> configuracao = const {}}) {
    final pedidos = <String>[];
    return (
      api: ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api/v1/archboard',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient((r) async {
          if (r.url.path.endsWith('/settings/viewer')) return json(configuracao);
          if (r.url.path.contains('/releases')) return json(publicacaoPara(r.url.path));
          final corpo = jsonDecode(r.body) as Map<String, dynamic>;
          pedidos.add(corpo['dataset'] as String);
          return corpo['dataset'] == 'vendas.total'
              ? json({
                  'fields': [
                    {'field': 'total', 'type': 'number'},
                  ],
                  'rows': [
                    {'total': 1100},
                  ],
                })
              : json({
                  'fields': [
                    {'field': 'vendedor', 'type': 'string'},
                    {'field': 'total', 'type': 'number'},
                  ],
                  'rows': [
                    {'vendedor': 'Ana', 'total': 150000},
                    {'vendedor': 'Bia', 'total': 10},
                  ],
                });
        }),
      ),
      pedidos: pedidos,
    );
  }

  Future<void> abrir(WidgetTester tester, ArchBoardApi api, {void Function(PedidoDeNavegacao)? aoNavegar}) async {
    tester.view.physicalSize = const Size(1300, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1', aoNavegar: aoNavegar)),
    ));
    await tester.pumpAndSettle();
  }

  /// Oculto por `visibility` fica dentro de um `Visibility` com a chave `hidden-<id>`.
  bool visivel(WidgetTester tester, String id) => find.byKey(ValueKey('hidden-$id')).evaluate().isEmpty;

  testWidgets('select do ranking passa pela condição e oculta o KPI; o espaço fica na grade', (tester) async {
    final s = servidor((_) => publicacao([
          no('r', 'widget', {'ref': 'ranking'}),
          no('c', 'condition', {'expr': 'valor == "Ana"'}),
          no('v', 'visibility', {
            'targets': ['kpi'],
          }),
        ], [('r:select', 'c:in'), ('c:true', 'v:toggle')]));
    await abrir(tester, s.api);
    final antes = tester.getRect(find.byKey(const ValueKey('cell-kpi')));
    expect(visivel(tester, 'kpi'), isTrue);

    await tester.tap(find.text('Bia'));
    await tester.pumpAndSettle();
    expect(visivel(tester, 'kpi'), isTrue);

    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(visivel(tester, 'kpi'), isFalse);
    expect(tester.getRect(find.byKey(const ValueKey('hidden-kpi'))), antes);
  });

  testWidgets('navigate entrega a rota e os parâmetros calculados ao app', (tester) async {
    final pedidos = <PedidoDeNavegacao>[];
    final s = servidor((_) => publicacao([
          no('r', 'widget', {'ref': 'ranking'}),
          no('n', 'navigate', {
            'target': {
              'type': 'route',
              'route': 'clientes.detalhe',
              'params': {'vendedor': 'maiusculas(valor)'},
            },
          }),
        ], [('r:select', 'n:go')]));
    await abrir(tester, s.api, aoNavegar: pedidos.add);
    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(pedidos.single, isA<NavegarParaRota>());
    final r = pedidos.single as NavegarParaRota;
    expect(r.rota, 'clientes.detalhe');
    expect(r.parametros, {'vendedor': 'ANA'});
  });

  testWidgets('popup de outro painel abre por slot; fechar emite closed', (tester) async {
    final s = servidor((caminho) => caminho.contains('detalhe')
        ? publicacao([], [], id: 'r2')
        : publicacao([
            no('r', 'widget', {'ref': 'ranking'}),
            no('p', 'popup', {
              'target': {
                'type': 'dashboard',
                'slot': 'detalhe',
                'variables': {'vendedor': 'valor'},
              },
            }),
            no('v', 'visibility', {
              'targets': ['kpi'],
            }),
          ], [('r:select', 'p:open'), ('p:closed', 'v:hide')]));
    await abrir(tester, s.api);
    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('popup-p')), findsOneWidget);
    expect(find.descendant(of: find.byKey(const ValueKey('popup-p')), matching: find.byType(ArchBoardViewer)), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('popup-close-p')));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('popup-p')), findsNothing);
    expect(visivel(tester, 'kpi'), isFalse);
  });

  testWidgets('temporizador do blueprint recarrega o KPI', (tester) async {
    final s = servidor((_) => publicacao([
          no('t', 'timer', {'intervalSeconds': 30}),
          no('k', 'widget', {'ref': 'kpi'}),
        ], [('t:tick', 'k:recarregar')]));
    await abrir(tester, s.api);
    final antes = s.pedidos.where((d) => d == 'vendas.total').length;
    await tester.pump(const Duration(seconds: 31));
    await tester.pumpAndSettle();
    expect(s.pedidos.where((d) => d == 'vendas.total').length, antes + 1);
    expect(s.pedidos.where((d) => d == 'vendas.porVendedor'), hasLength(1));
  });

  testWidgets('com blueprint.enabled desligado, o grafo não roda', (tester) async {
    final s = servidor(
        (_) => publicacao([
              no('r', 'widget', {'ref': 'ranking'}),
              no('v', 'visibility', {
                'targets': ['kpi'],
              }),
            ], [('r:select', 'v:hide')]),
        configuracao: {'blueprint.enabled': false});
    await abrir(tester, s.api);
    await tester.tap(find.text('Ana'));
    await tester.pumpAndSettle();
    expect(visivel(tester, 'kpi'), isTrue);
  });
}
