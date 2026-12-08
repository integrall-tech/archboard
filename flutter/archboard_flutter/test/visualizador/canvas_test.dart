import 'dart:convert';
import 'dart:math' as math;

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/visualizador/canvas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Canvas livre (tarefa 2.3): a tela fixa escalada com o ajuste do painel, posição, rotação e camada em pixels, e a
/// tela cheia.
void main() {
  group('escala', () {
    const tela = Size(1920, 1080);

    test('contain preserva a proporção pelo lado que cabe; cover pelo que sobra; stretch nos dois', () {
      expect(escalaDoCanvas(Ajuste.contain, tela, const Size(960, 960)), (sx: 0.5, sy: 0.5));
      expect(escalaDoCanvas(Ajuste.cover, tela, const Size(960, 1080)), (sx: 1.0, sy: 1.0));
      expect(escalaDoCanvas(Ajuste.stretch, tela, const Size(960, 1080)), (sx: 0.5, sy: 1.0));
    });

    test('sem altura conhecida, vale a largura', () {
      expect(escalaDoCanvas(Ajuste.contain, tela, const Size(480, double.infinity)), (sx: 0.25, sy: 0.25));
      expect(escalaDoCanvas(Ajuste.stretch, tela, const Size(480, 0)), (sx: 0.25, sy: 0.25));
    });

    test('fit desconhecido é contain', () {
      expect(ajusteDe(null), Ajuste.contain);
      expect(ajusteDe('cover'), Ajuste.cover);
      expect(ajusteDe('zoom'), Ajuste.contain);
    });
  });

  test('widgetsDoCanvas: só os de topo com pixels, ocultos fora, na ordem da camada (estável)', () {
    DashboardWidget w(String id, Map<String, Object?> p, {bool hidden = false, Map<String, Object?>? parent}) =>
        DashboardWidget.fromJson({
          'id': id,
          'type': 'text',
          'typeVersion': 1,
          'placement': p,
          'hidden': hidden,
          'parent': ?parent,
        });
    final lista = widgetsDoCanvas([
      w('a', {'x': 0, 'y': 0, 'w': 10, 'h': 10, 'z': 2}),
      w('b', {'x': 0, 'y': 0, 'w': 10, 'h': 10}),
      w('c', {'x': 0, 'y': 0, 'w': 10, 'h': 10, 'z': 2}),
      w('oculto', {'x': 0, 'y': 0, 'w': 10, 'h': 10}, hidden: true),
      w('grade', {
        'lg': {'x': 0, 'y': 0, 'w': 4, 'h': 4},
      }),
      w('filho', {'x': 0, 'y': 0, 'w': 10, 'h': 10}, parent: {'id': 'a'}),
    ]);
    expect(lista.map((w) => w.id), ['b', 'a', 'c']);
  });

  test('fundo: cor, gradiente linear com o ângulo do CSS e cor única', () {
    Color? cor(String hex) => Color(int.parse('ff${hex.substring(1)}', radix: 16));
    expect(fundoDoPainel('#102030', cor).cor, const Color(0xff102030));
    final g = fundoDoPainel({
      'type': 'linear',
      'angle': 90,
      'stops': ['#000000', '#ffffff'],
    }, cor)
        .gradiente as LinearGradient;
    expect((g.end as Alignment).x, closeTo(1, 1e-9));
    expect((g.end as Alignment).y, closeTo(0, 1e-9));
    expect(g.colors, [const Color(0xff000000), const Color(0xffffffff)]);
    expect(fundoDoPainel({
      'type': 'linear',
      'stops': ['#abcdef'],
    }, cor)
        .cor, const Color(0xffabcdef));
    expect(fundoDoPainel(null, cor), (cor: null, gradiente: null));
  });

  group('no visualizador', () {
    http.Response json(Object corpo) =>
        http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

    Map<String, Object?> publicacao({String fit = 'contain'}) => {
          'id': 'r1',
          'dashboardId': 'd1',
          'number': 1,
          'datasets': ['vendas.total'],
          'document': {
            'schemaVersion': 1,
            'name': 'Telão',
            'layout': {'mode': 'canvas', 'width': 1000, 'height': 500, 'fit': fit},
            'theme': {
              'background': {
                'type': 'linear',
                'angle': 180,
                'stops': ['#101820', '#203040'],
              },
            },
            'widgets': [
              {
                'id': 'kpi',
                'type': 'kpi-card',
                'typeVersion': 1,
                'placement': {'x': 100, 'y': 50, 'w': 400, 'h': 200, 'z': 1},
                'data': {
                  'dataset': 'vendas.total',
                  'mapping': {'value': 'total'},
                },
                'props': {'title': 'Faturamento'},
              },
              {
                'id': 'girado',
                'type': 'kpi-card',
                'typeVersion': 1,
                'placement': {'x': 600, 'y': 50, 'w': 300, 'h': 200, 'rotation': 90},
                'data': {
                  'dataset': 'vendas.total',
                  'mapping': {'value': 'total'},
                },
                'props': {'title': 'Girado'},
              },
            ],
          },
        };

    ArchBoardApi api(Map<String, Object?> Function() pub) => ArchBoardApi(
          baseUrl: 'https://erp.exemplo/api',
          token: ({bool renovar = false}) async => 'tk',
          httpClient: MockClient((r) async {
            if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
            if (r.url.path.contains('/releases')) return json(pub());
            return json({
              'fields': [
                {'field': 'total', 'type': 'number'},
              ],
              'rows': [
                {'total': 1100},
              ],
            });
          }),
        );

    Future<void> abrir(WidgetTester tester, ArchBoardApi api, Size tamanho) async {
      tester.view.physicalSize = tamanho;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(MaterialApp(home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1'))));
      await tester.pumpAndSettle();
    }

    testWidgets('contain: a tela de 1000x500 cabe na largura, centralizada, com os widgets escalados', (tester) async {
      await abrir(tester, api(publicacao), const Size(500, 800));
      final kpi = tester.getRect(find.byKey(const ValueKey('cell-kpi')));
      // Escala 0,5: (100, 50, 400x200) vira (50, 25, 200x100), a partir do canto da tela.
      final tela = tester.getRect(find.byKey(const ValueKey('archboard-canvas')));
      expect(kpi.left - tela.left, closeTo(50, 0.01));
      expect(kpi.width, closeTo(200, 0.01));
      expect(kpi.height, closeTo(100, 0.01));
      expect(find.text('Faturamento'), findsOneWidget);
      // Rotação em graus, em volta do centro do widget.
      final girado = tester.widget<Transform>(find
          .descendant(of: find.byKey(const ValueKey('canvas-item-girado')), matching: find.byType(Transform))
          .first);
      expect(girado.transform.getRotation().entry(1, 0), closeTo(math.sin(math.pi / 2), 1e-9));
      expect(find.descendant(of: find.byKey(const ValueKey('canvas-item-kpi')), matching: find.byType(Transform)),
          findsNothing);
      // Gradiente do tema no fundo da tela.
      final fundo = tester.widget<DecoratedBox>(find
          .descendant(of: find.byKey(const ValueKey('archboard-canvas-stage')), matching: find.byType(DecoratedBox))
          .first);
      expect((fundo.decoration as BoxDecoration).gradient, isA<LinearGradient>());
    });

    testWidgets('stretch: largura e altura com escalas diferentes', (tester) async {
      await abrir(tester, api(() => publicacao(fit: 'stretch')), const Size(500, 600));
      final tela = tester.getRect(find.byKey(const ValueKey('archboard-canvas')));
      final kpi = tester.getRect(find.byKey(const ValueKey('cell-kpi')));
      final sy = tela.height / 500;
      expect(kpi.width, closeTo(400 * 0.5, 0.01));
      expect(kpi.height, closeTo(200 * sy, 0.01));
      expect(sy, isNot(closeTo(0.5, 0.01)));
    });

    testWidgets('tela cheia mostra só o painel, maior; sair volta ao visualizador', (tester) async {
      await abrir(tester, api(publicacao), const Size(800, 1200));
      final antes = tester.getRect(find.byKey(const ValueKey('cell-kpi'))).width;
      await tester.tap(find.byKey(const ValueKey('canvas-fullscreen')));
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('canvas-fullscreen-view')), findsOneWidget);
      final cheia = tester.getRect(find.descendant(
          of: find.byKey(const ValueKey('canvas-fullscreen-view')), matching: find.byKey(const ValueKey('cell-kpi'))));
      // Tela de 800 de largura, sem a barra de filtros: escala 0,8.
      expect(cheia.width, closeTo(400 * 0.8, 0.01));
      expect(cheia.width, greaterThanOrEqualTo(antes));
      expect(find.text('Faturamento'), findsWidgets);

      await tester.tap(find.byKey(const ValueKey('canvas-fullscreen-exit')));
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('canvas-fullscreen-view')), findsNothing);
      expect(find.byKey(const ValueKey('canvas-fullscreen')), findsOneWidget);
    });
  });
}
