import 'dart:async';
import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Tempo real no visualizador (tarefas 5.1 e 5.2): o dataset `stream` é descoberto pela recusa de `/data`, os dados vêm
/// do canal, o contador mostra o valor e o sinal ao vivo, e o nó `stream` do blueprint recebe as mensagens.
void main() {
  http.StreamedResponse json(Object corpo, {int status = 200, String tipo = 'application/json'}) =>
      http.StreamedResponse(Stream.value(utf8.encode(jsonEncode(corpo))), status, headers: {'content-type': tipo});

  Map<String, Object?> w(String id, String tipo, String dataset, {int x = 0}) => {
    'id': id,
    'type': tipo,
    'typeVersion': 1,
    'placement': {
      'lg': {'x': x, 'y': 0, 'w': 8, 'h': 10},
    },
    'data': {
      'dataset': dataset,
      'mapping': {'value': 'v'},
      'params': {},
    },
    'props': {'title': id},
  };

  Map<String, Object?> publicacao() => {
    'id': 'r1',
    'dashboardId': 'd1',
    'number': 1,
    'datasets': ['linha.velocidade', 'vendas.total'],
    'document': {
      'schemaVersion': 1,
      'name': 'Linha',
      'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
      'widgets': [
        w('velocidade', 'counter', 'linha.velocidade'),
        w('kpiAoVivo', 'kpi-card', 'linha.velocidade', x: 8),
        w('total', 'kpi-card', 'vendas.total', x: 16),
      ],
      'blueprint': {
        'nodes': [
          {'id': 's', 'kind': 'stream', 'ref': 'velocidade', 'x': 0, 'y': 0},
          {'id': 'c', 'kind': 'condition', 'expr': 'valor.v > 100', 'x': 0, 'y': 0},
          {
            'id': 'o',
            'kind': 'visibility',
            'targets': ['total'],
            'x': 0,
            'y': 0,
          },
        ],
        'edges': [
          {'from': 's:message', 'to': 'c:in'},
          {'from': 'c:true', 'to': 'o:hide'},
        ],
      },
    },
  };

  ({ArchBoardApi api, StreamController<List<int>> canal, List<Uri> canais, List<String> dados}) servidor() {
    final canal = StreamController<List<int>>();
    final canais = <Uri>[];
    final dados = <String>[];
    return (
      api: ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api/archboard/v1',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient.streaming((r, corpo) async {
          final caminho = r.url.path;
          if (caminho.endsWith('/settings/viewer')) return json(<String, Object?>{});
          if (caminho.contains('/releases')) return json(publicacao());
          if (caminho.contains('/streams/')) {
            canais.add(r.url);
            return http.StreamedResponse(canal.stream, 200, headers: {'content-type': 'text/event-stream'});
          }
          final pedido = jsonDecode(await corpo.bytesToString()) as Map<String, dynamic>;
          dados.add(pedido['dataset'] as String);
          if (pedido['dataset'] == 'linha.velocidade') {
            return json(
              {'status': 400, 'code': 'dataset.stream.wrong-type', 'dataset': 'linha.velocidade'},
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
      ),
      canal: canal,
      canais: canais,
      dados: dados,
    );
  }

  void enviar(StreamController<List<int>> canal, String evento, Object dados, {String? id}) =>
      canal.add(utf8.encode('${id == null ? '' : 'id: $id\n'}event: $evento\ndata: ${jsonEncode(dados)}\n\n'));

  bool visivel(WidgetTester tester, String id) => find.byKey(ValueKey('hidden-$id')).evaluate().isEmpty;

  testWidgets('dataset stream: um canal, o contador ao vivo, aviso no widget que não aceita, e o nó stream', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1300, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final s = servidor();
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ArchBoardViewer(api: s.api, releaseId: 'r1'),
        ),
      ),
    );
    // Sem pumpAndSettle: o contador fica carregando (com animação) até a primeira entrega do canal.
    for (var i = 0; i < 6; i++) {
      await tester.pump(const Duration(milliseconds: 50));
    }
    expect(find.byKey(const ValueKey('cell-velocidade')), findsOneWidget);

    // Um canal para os dois widgets do dataset, identificado pelo primeiro; `/data` não é chamado de novo para ele.
    expect(s.canais, hasLength(1));
    expect(s.canais.single.path, endsWith('/streams/linha.velocidade'));
    expect(s.canais.single.queryParameters, {'releaseId': 'r1', 'widgetId': 'velocidade'});
    expect(s.dados.where((d) => d == 'linha.velocidade'), hasLength(1));
    expect(find.text('Este widget não mostra dados de tempo real.'), findsOneWidget);
    expect(visivel(tester, 'total'), isTrue);

    enviar(s.canal, 'status', {'state': 'connected'});
    enviar(s.canal, 'data', {
      'mode': 'append',
      'window': 5,
      'rows': [
        {'v': 42},
      ],
    }, id: '1');
    await tester.pumpAndSettle();
    expect(find.text('42'), findsOneWidget);
    expect(find.byKey(const ValueKey('live-velocidade-connected')), findsOneWidget);
    expect(find.byTooltip('Ao vivo'), findsOneWidget);
    expect(visivel(tester, 'total'), isTrue);

    // `replace` troca os dados; a mensagem acima do limite segue pela condição e o nó `visibility` oculta o total.
    enviar(s.canal, 'data', {
      'mode': 'replace',
      'sampled': true,
      'rows': [
        {'v': 90},
        {'v': 130},
      ],
    }, id: '2');
    await tester.pumpAndSettle();
    expect(find.text('130'), findsOneWidget);
    expect(find.byKey(const ValueKey('live-velocidade-connected-sampled')), findsOneWidget);
    expect(visivel(tester, 'total'), isFalse);

    // Servidor fecha: os dados ficam, e o sinal passa a reconectando.
    await s.canal.close();
    await tester.pump();
    await tester.pump();
    expect(find.text('130'), findsOneWidget);
    expect(find.byKey(const ValueKey('live-velocidade-reconnecting-sampled')), findsOneWidget);

    // Sai da tela: o canal é fechado e nenhum temporizador fica pendente.
    await tester.pumpWidget(const SizedBox());
    await tester.pump(const Duration(seconds: 2));
  });
}
