import 'dart:convert';

import 'package:archboard_flutter/src/api/cliente.dart';
import 'package:archboard_flutter/src/api/problema.dart';
import 'package:archboard_flutter/src/api/tipos.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// O cliente da API (tarefa 1.3): token do app em toda chamada, 401 com renovação e uma repetição, erros em
/// `problem+json` com o `code` estável.
void main() {
  final release = {
    'id': 'r1',
    'dashboardId': 'd1',
    'number': 3,
    'datasets': ['vendas.total'],
    'document': {'schemaVersion': 1, 'name': 'P', 'layout': {'mode': 'grid'}, 'widgets': <Object>[]},
  };

  // JSON é sempre UTF-8 (RFC 8259); o corpo vai em bytes, como o servidor manda.
  http.Response json(Object corpo, [int status = 200, String tipo = 'application/json']) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), status, headers: {'content-type': tipo});

  test('leva o token, o idioma e só chave e parâmetros no pedido de dados', () async {
    final pedidos = <http.Request>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api/v1/archboard/',
      token: ({bool renovar = false}) async => 'tok-1',
      locale: 'pt-BR',
      httpClient: MockClient((r) async {
        pedidos.add(r);
        return json({'fields': [{'field': 'total', 'type': 'number', 'unit': 'BRL'}], 'rows': [{'total': 10}]});
      }),
    );
    final dados = await api.queryData(const DataRequest(releaseId: 'r1', widgetId: 'w1', dataset: 'vendas.total',
        params: {'periodo': {'inicio': '2026-11-01', 'fim': '2026-11-30'}}));
    expect(dados.rows.single['total'], 10);
    expect(dados.field('total')?.unit, 'BRL');
    final p = pedidos.single;
    expect(p.url.toString(), 'https://erp.exemplo/api/v1/archboard/data');
    expect(p.headers['Authorization'], 'Bearer tok-1');
    expect(p.headers['Accept-Language'], 'pt-BR');
    expect(jsonDecode(p.body), {
      'releaseId': 'r1',
      'widgetId': 'w1',
      'dataset': 'vendas.total',
      'params': {'periodo': {'inicio': '2026-11-01', 'fim': '2026-11-30'}},
    });
  });

  test('401: pede token novo ao app e repete uma vez', () async {
    final tokens = <String?>[];
    var renovacoes = 0;
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async {
        if (renovar) renovacoes++;
        return renovar ? 'novo' : 'velho';
      },
      httpClient: MockClient((r) async {
        tokens.add(r.headers['Authorization']);
        return r.headers['Authorization'] == 'Bearer novo' ? json(release) : json({'code': 'auth.unauthenticated'}, 401);
      }),
    );
    final r = await api.releaseForSlot('vendax.comercial');
    expect(r.id, 'r1');
    expect(tokens, ['Bearer velho', 'Bearer novo']);
    expect(renovacoes, 1);
  });

  test('401 de novo depois da renovação: sobe o problema, sem terceira tentativa', () async {
    var chamadas = 0;
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async => 't',
      httpClient: MockClient((r) async {
        chamadas++;
        return json({'code': 'auth.unauthenticated', 'status': 401}, 401, 'application/problem+json');
      }),
    );
    await expectLater(api.release('r1'),
        throwsA(isA<ArchBoardProblem>().having((p) => p.code, 'code', 'auth.unauthenticated')));
    expect(chamadas, 2);
  });

  test('erro em problem+json: código, status, detalhe e extensões', () async {
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async => 't',
      httpClient: MockClient((r) async => json(
          {'code': 'data.dataset.not-found', 'status': 404, 'detail': 'Não existe.', 'dataset': 'x'},
          404,
          'application/problem+json')),
    );
    await expectLater(
      api.queryData(const DataRequest(releaseId: 'r1', widgetId: 'w', dataset: 'x')),
      throwsA(isA<ArchBoardProblem>()
          .having((p) => p.code, 'code', 'data.dataset.not-found')
          .having((p) => p.status, 'status', 404)
          .having((p) => p.detail, 'detail', 'Não existe.')
          .having((p) => p.extensions['dataset'], 'dataset', 'x')),
    );
  });

  test('erro sem problem+json vira client.http; falha de rede vira client.network', () async {
    final semProblema = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async => null,
      httpClient: MockClient((r) async => http.Response('<html>502</html>', 502, headers: {'content-type': 'text/html'})),
    );
    await expectLater(semProblema.viewerSettings(),
        throwsA(isA<ArchBoardProblem>().having((p) => p.code, 'code', ClientError.http)));
    final semRede = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async => null,
      httpClient: MockClient((r) async => throw http.ClientException('sem rede')),
    );
    await expectLater(semRede.viewerSettings(),
        throwsA(isA<ArchBoardProblem>().having((p) => p.code, 'code', ClientError.network).having((p) => p.status, 'status', 0)));
  });

  test('a publicação guarda o documento como veio', () async {
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/a',
      token: ({bool renovar = false}) async => 't',
      httpClient: MockClient((r) async => json(release)),
    );
    final r = await api.release('r1');
    expect(r.document['schemaVersion'], 1);
    expect(r.dashboard.name, 'P');
  });
}
