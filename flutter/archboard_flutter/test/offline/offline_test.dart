// Tarefa 7.4: o painel da fase 1 do web, com os dados do protótipo, sem conexão e na volta da conexão (spec
// flutter-viewer, "Uso offline da última publicação"; RFC-005, `mobile.offline-cache`). Também o que nunca vai para o
// aparelho: o token do app e os dados de tempo real.
import 'dart:async';
import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:clock/clock.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import '../apoio/prototipo.dart';

const _tela = Size(1280, 1600);

/// Um teste de widget inteiro no relógio do teste (29/11/2026, 10:00): o período "este mês" depende do dia, e uma
/// reconstrução fora dele (com o dia real) mudaria os parâmetros e as chamadas.
void _noDia(String descricao, WidgetTesterCallback corpo) =>
    testWidgets(descricao, (tester) => withClock(Clock.fixed(DateTime(2026, 11, 29, 10)), () => corpo(tester)));
const _aviso = ValueKey('viewer-offline');

/// Os textos visíveis de cada widget do painel, por id.
Map<String, List<String>> _textos(WidgetTester tester, Map<String, dynamic> painel) => {
  for (final w in painel['widgets'] as List)
    (w as Map)['id'] as String: [
      for (final r in tester.widgetList<RichText>(
        find.descendant(of: find.byKey(ValueKey('cell-${w['id']}')), matching: find.byType(RichText)),
      ))
        r.text.toPlainText(),
    ],
};

/// Os pedidos de dados ao servidor (sem publicação e configuração).
int _pedidosDeDados(List<http.Request> pedidos) => pedidos.where((r) => r.url.path.endsWith('/data')).length;

void main() {
  _noDia('painel já visto abre sem conexão com os mesmos valores em cada widget e a hora da atualização', (
    tester,
  ) async {
    final guarda = GuardaEmMemoria();
    var offline = false;
    final painel = await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: guarda, semRede: () => offline);
    final online = _textos(tester, painel);
    expect(online['kpi-faturamento'], contains('Faturamento'));
    expect(find.byKey(_aviso), findsNothing);

    // O app fechado e aberto de novo, agora sem rede.
    offline = true;
    await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: guarda, semRede: () => offline);
    expect(_textos(tester, painel), online);
    expect(find.byKey(_aviso), findsOneWidget);
    // A hora em que os dados guardados chegaram (10:00, a do relógio do teste).
    expect(find.descendant(of: find.byKey(_aviso), matching: find.textContaining('10:00')), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  _noDia('painel nunca visto, sem conexão: aviso de erro, sem travar', (tester) async {
    await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: GuardaEmMemoria(), semRede: () => true);
    expect(find.byKey(const ValueKey('viewer-error')), findsOneWidget);
    expect(find.byKey(_aviso), findsNothing);
    expect(tester.takeException(), isNull);
  });

  _noDia('a conexão cai com o painel aberto: ficam os últimos dados com o aviso; ela volta e o app recarrega', (
    tester,
  ) async {
    final guarda = GuardaEmMemoria();
    final pedidos = <http.Request>[];
    var offline = false;
    final painel = await abrirPainelDoE2e(
      tester,
      'fase1/painel.json',
      _tela,
      guarda: guarda,
      semRede: () => offline,
      pedidos: pedidos,
    );
    final online = _textos(tester, painel);

    // Cai a rede; a atualização automática do painel (refresh de 300 s) falha.
    offline = true;
    await tester.pump(const Duration(seconds: 300));
    await tester.pumpAndSettle();
    expect(find.byKey(_aviso), findsOneWidget);
    expect(_textos(tester, painel), online);

    // A rede volta: na próxima tentativa (5 s), o app recarrega os dados e tira o aviso.
    final antes = _pedidosDeDados(pedidos);
    offline = false;
    for (var i = 0; i < 3; i++) {
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
    }
    expect(find.byKey(_aviso), findsNothing);
    expect(_pedidosDeDados(pedidos), greaterThan(antes));
    expect(_textos(tester, painel), online);
    expect(tester.takeException(), isNull);
  });

  _noDia('com a rede ainda fora, as tentativas seguem sem acumular erro na tela', (tester) async {
    final guarda = GuardaEmMemoria();
    var offline = false;
    final painel = await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: guarda, semRede: () => offline);
    final online = _textos(tester, painel);
    offline = true;
    await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: guarda, semRede: () => offline);
    for (var i = 0; i < 12; i++) {
      await tester.pump(const Duration(seconds: 5));
    }
    await tester.pumpAndSettle();
    expect(find.byKey(_aviso), findsOneWidget);
    expect(find.byKey(const ValueKey('viewer-error')), findsNothing);
    expect(_textos(tester, painel), online);
    expect(tester.takeException(), isNull);
  });

  _noDia('o token do app não vai para a guarda', (tester) async {
    const token = 'token-do-app-7f3a9c';
    final guarda = GuardaEmMemoria();
    final pedidos = <http.Request>[];
    await abrirPainelDoE2e(tester, 'fase1/painel.json', _tela, guarda: guarda, pedidos: pedidos, token: token);
    expect(pedidos.first.headers['authorization'] ?? pedidos.first.headers['Authorization'], contains(token));
    expect(guarda.valores, isNotEmpty);
    for (final MapEntry(:key, :value) in guarda.valores.entries) {
      expect('$key$value', isNot(contains(token)), reason: key);
    }
  });

  _noDia('os dados de tempo real não vão para a guarda', (tester) async {
    final guarda = GuardaEmMemoria();
    final canal = StreamController<List<int>>();
    addTearDown(canal.close);
    http.StreamedResponse json(Object corpo, {int status = 200, String tipo = 'application/json'}) =>
        http.StreamedResponse(Stream.value(utf8.encode(jsonEncode(corpo))), status, headers: {'content-type': tipo});
    Map<String, Object?> kpi(String id, String dataset, int x, {String tipo = 'kpi-card'}) => {
      'id': id,
      'type': tipo,
      'typeVersion': 1,
      'placement': {
        'lg': {'x': x, 'y': 0, 'w': 8, 'h': 10},
      },
      'data': {
        'dataset': dataset,
        'mapping': {'value': 'v'},
        'params': <String, Object?>{},
      },
      'props': {'title': id, 'format': 'integer'},
    };
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient.streaming((r, corpo) async {
        final caminho = r.url.path;
        if (caminho.endsWith('/settings/viewer')) return json(<String, Object?>{});
        if (caminho.contains('/releases')) {
          return json({
            'id': 'r1',
            'dashboardId': 'd1',
            'number': 1,
            'datasets': ['linha.velocidade', 'vendas.total'],
            'document': {
              'schemaVersion': 1,
              'name': 'Linha',
              'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
              'widgets': [kpi('aoVivo', 'linha.velocidade', 0, tipo: 'counter'), kpi('total', 'vendas.total', 8)],
            },
          });
        }
        if (caminho.contains('/streams/')) {
          return http.StreamedResponse(canal.stream, 200, headers: {'content-type': 'text/event-stream'});
        }
        final pedido = jsonDecode(await corpo.bytesToString()) as Map<String, dynamic>;
        if (pedido['dataset'] == 'linha.velocidade') {
          return json(
            {'status': 400, 'code': 'dataset.stream.wrong-type'},
            status: 400,
            tipo: 'application/problem+json',
          );
        }
        return json({
          'fields': [
            {'field': 'v', 'type': 'number'},
          ],
          'rows': [
            {'v': 1100},
          ],
        });
      }),
    );
    tester.view.physicalSize = const Size(1300, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await withClock(Clock.fixed(DateTime(2026, 11, 29, 10)), () async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: ArchBoardViewer(api: api, releaseId: 'r1', guarda: guarda),
          ),
        ),
      );
      await tester.pump(const Duration(milliseconds: 100));
    });
    canal.add(utf8.encode('event: status\ndata: {"state":"connected"}\n\n'));
    canal.add(
      utf8.encode(
        'id: 1\nevent: data\ndata: ${jsonEncode({
          'mode': 'replace',
          'rows': [
            {'v': 4242},
          ],
        })}\n\n',
      ),
    );
    for (var i = 0; i < 5; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
    expect(find.text('4.242'), findsOneWidget);
    expect(find.text('1.100'), findsOneWidget);
    // Guardados: publicação, configuração e os dados do dataset comum; do canal, nada.
    expect(guarda.valores.keys.where((k) => k.contains('|dados|')), hasLength(1));
    for (final MapEntry(:key, :value) in guarda.valores.entries) {
      expect(value, isNot(contains('4242')), reason: key);
      expect(value, isNot(contains('linha.velocidade|')), reason: key);
    }
    await tester.pumpWidget(const SizedBox());
  });
}
