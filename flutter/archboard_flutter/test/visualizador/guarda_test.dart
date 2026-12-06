import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Cache no aparelho (tarefa 5.3; spec "Uso offline da última publicação").
void main() {
  group('guarda em arquivos', () {
    late Directory pasta;
    setUp(() => pasta = Directory.systemTemp.createTempSync('archboard-guarda'));
    tearDown(() => pasta.deleteSync(recursive: true));

    test('grava e lê por chave; chave ausente é nula; pasta criada na hora', () async {
      final g = GuardaEmArquivos(Directory('${pasta.path}/usuario-1'));
      expect(await g.ler('a'), isNull);
      await g.gravar('a', 'um');
      await g.gravar('a', 'dois');
      await g.gravar('b|com/barra?e=parametros', 'três');
      expect(await g.ler('a'), 'dois');
      expect(await g.ler('b|com/barra?e=parametros'), 'três');
      expect(Directory('${pasta.path}/usuario-1').listSync().where((f) => f.path.endsWith('.tmp')), isEmpty);
    });

    test('arquivo de outra chave ou corrompido é "não guardado"', () async {
      final g = GuardaEmArquivos(pasta);
      await g.gravar('a', 'um');
      final arquivo = pasta.listSync().single as File;
      arquivo.writeAsStringSync(jsonEncode({'chave': 'outra', 'valor': 'x'}));
      expect(await g.ler('a'), isNull);
      arquivo.writeAsStringSync('{quebrado');
      expect(await g.ler('a'), isNull);
    });
  });

  http.Response json(Object corpo, [int status = 200]) => http.Response.bytes(utf8.encode(jsonEncode(corpo)), status,
      headers: {'content-type': status >= 400 ? 'application/problem+json' : 'application/json'});

  final publicacao = {
    'id': 'r1',
    'dashboardId': 'd1',
    'number': 1,
    'datasets': ['vendas.total'],
    'document': {
      'schemaVersion': 1,
      'name': 'Comercial',
      'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
      'widgets': [
        {
          'id': 'a',
          'type': 'kpi-card',
          'typeVersion': 1,
          'placement': {
            'lg': {'x': 0, 'y': 0, 'w': 12, 'h': 6},
          },
          'data': {
            'dataset': 'vendas.total',
            'mapping': {'value': 'total'},
          },
          'props': {'title': 'Faturamento', 'format': 'integer'},
        },
      ],
    },
  };

  /// Servidor falso com a rede ligável; `total` é o valor que os dados devolvem.
  ({ArchBoardApi api, List<String> pedidos}) servidor(
      {required bool Function() semRede, int Function()? total, Map<String, Object?> configuracao = const {}, int? recusa}) {
    final pedidos = <String>[];
    return (
      api: ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api/v1/archboard',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient((r) async {
          if (semRede()) throw http.ClientException('sem rede');
          if (recusa != null) return json({'type': 'about:blank', 'status': recusa, 'code': 'x', 'title': 'x'}, recusa);
          pedidos.add(r.url.path);
          if (r.url.path.endsWith('/settings/viewer')) return json(configuracao);
          if (r.url.path.contains('/releases')) return json(publicacao);
          return json({
            'fields': [
              {'field': 'total', 'type': 'number'},
            ],
            'rows': [
              {'total': total?.call() ?? 1100},
            ],
          });
        }),
      ),
      pedidos: pedidos,
    );
  }

  Future<void> abrir(WidgetTester tester, ArchBoardApi api, GuardaLocal guarda) async {
    tester.view.physicalSize = const Size(1300, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: ArchBoardViewer(
          key: UniqueKey(),
          api: api,
          releaseId: 'r1',
          guarda: guarda,
          intervaloDeReconexao: const Duration(seconds: 5),
        ),
      ),
    ));
    await tester.pumpAndSettle();
  }

  testWidgets('sem conexão, o painel já visto abre com os últimos dados e a hora; a conexão volta e recarrega',
      (tester) async {
    final guarda = GuardaEmMemoria();
    var offline = false;
    var total = 1100;
    final s = servidor(semRede: () => offline, total: () => total);

    await abrir(tester, s.api, guarda);
    expect(find.text('1.100'), findsOneWidget);
    expect(guarda.valores, hasLength(3)); // publicação, configuração e dados

    offline = true;
    await abrir(tester, s.api, guarda);
    await tester.pumpAndSettle();
    expect(find.text('Faturamento'), findsOneWidget);
    expect(find.text('1.100'), findsOneWidget);
    expect(find.byKey(const ValueKey('viewer-offline')), findsOneWidget);

    offline = false;
    total = 1500;
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(find.text('1.500'), findsOneWidget);
    expect(find.byKey(const ValueKey('viewer-offline')), findsNothing);
  });

  testWidgets('com mobile.offline-cache desligado, nada é guardado', (tester) async {
    final guarda = GuardaEmMemoria();
    final s = servidor(semRede: () => false, configuracao: {'mobile.offline-cache': false});
    await abrir(tester, s.api, guarda);
    expect(find.text('1.100'), findsOneWidget);
    expect(guarda.valores, isEmpty);
  });

  testWidgets('recusa do servidor não abre a guarda', (tester) async {
    final guarda = GuardaEmMemoria();
    await abrir(tester, servidor(semRede: () => false).api, guarda);
    expect(guarda.valores, isNotEmpty);

    await abrir(tester, servidor(semRede: () => false, recusa: 403).api, guarda);
    await tester.pumpAndSettle();
    expect(find.text('Faturamento'), findsNothing);
    expect(find.byKey(const ValueKey('viewer-error')), findsOneWidget);
  });
}
