import 'dart:async';
import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/api/sse.dart';
import 'package:archboard_flutter/src/api/tipos.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Cliente SSE (tarefa 5.1): os eventos como o `sse.ts` do web, os cabeçalhos do cliente e a retomada.
void main() {
  group('eventoDoBloco', () {
    test('id, nome e dados em JSON', () {
      final e = eventoDoBloco('id: 7\nevent: data\ndata: {"rows":[{"v":1}]}')!;
      expect(e.id, '7');
      expect(e.evento, 'data');
      expect(e.dados, {
        'rows': [
          {'v': 1},
        ],
      });
    });

    test('várias linhas de data juntam com quebra; texto que não é JSON fica texto; sem event é message', () {
      final e = eventoDoBloco('data: linha 1\r\ndata: linha 2')!;
      expect(e.evento, 'message');
      expect(e.dados, 'linha 1\nlinha 2');
    });

    test('comentário (batimento) e bloco sem dados não viram evento', () {
      expect(eventoDoBloco(': ping'), isNull);
      expect(eventoDoBloco('event: status'), isNull);
    });
  });

  test('eventosSse junta pedaços partidos no meio e aceita \\r\\n', () async {
    final pedacos = [
      'data: {"a"',
      ':1}\n',
      '\nid: 2\r\nevent: data\r\n',
      'data: 2\r\n\r\n: ping\n\n',
      'data: resto sem fim',
    ];
    final eventos = await eventosSse(Stream.fromIterable([for (final p in pedacos) utf8.encode(p)])).toList();
    expect(eventos.map((e) => e.dados), [
      {'a': 1},
      2,
    ]);
    expect(eventos.last.id, '2');
  });

  group('abrirCanal', () {
    const canal = CanalDeTempoReal(releaseId: 'r 1', widgetId: 'w1', dataset: 'linha.velocidade');

    http.StreamedResponse sse(List<String> blocos, {int status = 200}) => http.StreamedResponse(
      Stream.fromIterable([for (final b in blocos) utf8.encode('$b\n\n')]),
      status,
      headers: {'content-type': 'text/event-stream'},
    );

    test('caminho, cabeçalhos e eventos até o servidor fechar', () async {
      late http.BaseRequest pedido;
      final api = ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api/archboard/v1/',
        token: ({bool renovar = false}) async => 'tk',
        locale: 'es',
        httpClient: MockClient.streaming((r, _) async {
          pedido = r;
          return sse(['event: status\ndata: {"state":"connected"}', 'id: 9\nevent: data\ndata: {"rows":[]}']);
        }),
      );
      final eventos = <EventoDoCanal>[];
      await api.abrirCanal(canal, eventos.add, ultimoId: '8');
      expect(pedido.method, 'GET');
      expect(
        pedido.url.toString(),
        'https://erp.exemplo/api/archboard/v1/streams/linha.velocidade?releaseId=r+1&widgetId=w1',
      );
      expect(pedido.headers['Authorization'], 'Bearer tk');
      expect(pedido.headers['Accept-Language'], 'es');
      expect(pedido.headers['Last-Event-ID'], '8');
      expect(pedido.headers['Accept'], startsWith('text/event-stream'));
      expect(eventos.map((e) => e.evento), ['status', 'data']);
      expect(eventos.last.id, '9');
    });

    test('401 pede novo token e tenta uma vez mais', () async {
      final tokens = <String?>[];
      final api = ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api',
        token: ({bool renovar = false}) async => renovar ? 'novo' : 'velho',
        httpClient: MockClient.streaming((r, _) async {
          tokens.add(r.headers['Authorization']);
          return tokens.length == 1 ? sse([], status: 401) : sse(['event: data\ndata: {"rows":[]}']);
        }),
      );
      final eventos = <EventoDoCanal>[];
      await api.abrirCanal(canal, eventos.add);
      expect(tokens, ['Bearer velho', 'Bearer novo']);
      expect(eventos, hasLength(1));
    });

    test('recusa do servidor vem como problem+json, com o status', () async {
      final api = ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient(
          (r) async => http.Response(
            jsonEncode({'status': 429, 'code': 'stream.too-many-subscriptions'}),
            429,
            headers: {'content-type': 'application/problem+json'},
          ),
        ),
      );
      await expectLater(
        api.abrirCanal(canal, (_) {}),
        throwsA(
          isA<ArchBoardProblem>()
              .having((p) => p.status, 'status', 429)
              .having((p) => p.code, 'code', 'stream.too-many-subscriptions'),
        ),
      );
    });

    test('queda no meio do fluxo é erro de rede; cancelar termina sem erro', () async {
      final corpo = StreamController<List<int>>();
      final api = ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient.streaming((r, _) async => http.StreamedResponse(corpo.stream, 200)),
      );
      final eventos = <EventoDoCanal>[];
      final aberto = api.abrirCanal(canal, eventos.add);
      corpo.add(utf8.encode('event: data\ndata: {"rows":[]}\n\n'));
      corpo.addError(const SocketExceptionFalsa());
      await expectLater(aberto, throwsA(isA<ArchBoardProblem>().having((p) => p.status, 'status', 0)));
      expect(eventos, hasLength(1));

      final outro = StreamController<List<int>>();
      final cancelar = Completer<void>();
      final api2 = ArchBoardApi(
        baseUrl: 'https://erp.exemplo/api',
        token: ({bool renovar = false}) async => 'tk',
        httpClient: MockClient.streaming((r, _) async => http.StreamedResponse(outro.stream, 200)),
      );
      final aberto2 = api2.abrirCanal(canal, (_) {}, cancelado: cancelar.future);
      await Future<void>.delayed(Duration.zero);
      cancelar.complete();
      await aberto2;
      expect(outro.hasListener, isFalse);
    });
  });
}

class SocketExceptionFalsa implements Exception {
  const SocketExceptionFalsa();
}
