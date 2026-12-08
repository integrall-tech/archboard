import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/telao.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Widgets de telão no visualizador (tarefa 3.5), como os do `telao.tsx` do web: título do painel com relógio,
/// moldura e fundo em gradiente, sem dados e sem a moldura de cartão.
void main() {
  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Map<String, Object?> w(String id, String tipo, Map<String, Object?> placement, Map<String, Object?> props) =>
      {'id': id, 'type': tipo, 'typeVersion': 1, 'placement': placement, 'props': props};

  Future<List<http.BaseRequest>> abrir(WidgetTester tester, List<Object?> widgets, {String modo = 'grid'}) async {
    final pedidos = <http.BaseRequest>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        pedidos.add(r);
        if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
        return json({
          'id': 'r1',
          'dashboardId': 'd1',
          'number': 1,
          'datasets': <String>[],
          'document': {
            'schemaVersion': 1,
            'name': 'Telão',
            'layout': modo == 'grid'
                ? {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8}
                : {'mode': 'canvas', 'width': 1920, 'height': 1080, 'fit': 'contain'},
            'widgets': widgets,
          },
        });
      }),
    );
    tester.view.physicalSize = const Size(1300, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1'))));
    await tester.pumpAndSettle();
    return pedidos;
  }

  test('fonte do título: pela altura, até 96, sem passar da largura', () {
    expect(fonteDoTitulo(const Size(1840, 96), 'Vendas', subtitulo: false, relogio: false), 53);
    expect(fonteDoTitulo(const Size(1840, 400), 'Vendas', subtitulo: false, relogio: false), 96);
    expect(fonteDoTitulo(const Size(1840, 96), 'Vendas', subtitulo: true, relogio: false), 40);
    // Título longo em cartão estreito: a largura manda, com mínimo de 14.
    expect(fonteDoTitulo(const Size(300, 96), 'Faturamento consolidado do trimestre', subtitulo: false, relogio: false), 14);
    expect(fonteDoTitulo(const Size(100, 96), 'Faturamento consolidado do trimestre', subtitulo: false, relogio: true), 14);
  });

  testWidgets('panel-title, frame e backdrop na grade: sem dados e sem moldura de cartão', (tester) async {
    final pedidos = await abrir(tester, [
      w('t', 'panel-title', {'lg': {'x': 0, 'y': 0, 'w': 24, 'h': 5}},
          {'title': {'pt-BR': 'Vendas ao vivo', 'en-US': 'Live sales'}, 'subtitle': 'Novembro', 'clock': true, 'align': 'center'}),
      w('f', 'frame', {'lg': {'x': 0, 'y': 5, 'w': 12, 'h': 12}},
          {'title': 'Equipe Norte', 'borderColor': '#1c7ed6', 'borderWidth': 3, 'radius': 8}),
      w('b', 'backdrop', {'lg': {'x': 12, 'y': 5, 'w': 12, 'h': 12}},
          {'fill': {'type': 'linear', 'angle': 135, 'stops': ['#0b1d2a', '#081318']}, 'opacity': 0.5}),
    ]);

    // Nenhum pedido de dados: só a publicação e as configurações.
    expect(pedidos.where((r) => r.url.path.contains('/data')), isEmpty);

    expect(find.text('Vendas ao vivo'), findsOneWidget);
    expect(find.text('Novembro'), findsOneWidget);
    final relogio = tester.widget<Text>(find.byKey(const ValueKey('panel-title-clock')));
    expect(relogio.data, matches(RegExp(r'^\d{2}:\d{2}$')));
    expect(tester.getSemantics(find.text('Vendas ao vivo')).flagsCollection.isHeader, isTrue);

    expect(find.text('Equipe Norte'), findsOneWidget);
    final moldura = tester.widget<DecoratedBox>(find.byKey(const ValueKey('frame-box'))).decoration as BoxDecoration;
    expect(moldura.border, Border.all(color: const Color(0xFF1C7ED6), width: 3));
    expect(moldura.borderRadius, BorderRadius.circular(8));

    final fundo = tester.widget<Opacity>(find.byKey(const ValueKey('backdrop-fill')));
    expect(fundo.opacity, 0.5);
    final gradiente = (tester.widget<DecoratedBox>(
      find.descendant(of: find.byKey(const ValueKey('backdrop-fill')), matching: find.byType(DecoratedBox)),
    ).decoration as BoxDecoration).gradient as LinearGradient;
    expect(gradiente.colors, const [Color(0xFF0B1D2A), Color(0xFF081318)]);

    // Sem a moldura de cartão: a célula não desenha borda nem fundo próprios.
    for (final id in ['t', 'f', 'b']) {
      final d = tester.widget<Container>(find.byKey(ValueKey('cell-$id'))).decoration as BoxDecoration?;
      expect(d?.border, isNull, reason: id);
      expect(d?.color, isNull, reason: id);
    }
    expect(find.textContaining('não pôde ser exibido'), findsNothing);
  });

  testWidgets('no canvas, o backdrop sem preenchimento usa o gradiente padrão', (tester) async {
    await abrir(tester, [
      w('b', 'backdrop', {'x': 0, 'y': 0, 'w': 1920, 'h': 1080}, {}),
      w('t', 'panel-title', {'x': 40, 'y': 24, 'w': 1840, 'h': 96}, {'title': 'Operação'}),
    ], modo: 'canvas');
    final gradiente = (tester.widget<DecoratedBox>(
      find.descendant(of: find.byKey(const ValueKey('backdrop-fill')), matching: find.byType(DecoratedBox)),
    ).decoration as BoxDecoration).gradient as LinearGradient;
    expect(gradiente.colors, const [Color(0xFF0B1D2A), Color(0xFF081318)]);
    expect(find.text('Operação'), findsOneWidget);
    expect(find.byKey(const ValueKey('panel-title-clock')), findsNothing);
  });
}
