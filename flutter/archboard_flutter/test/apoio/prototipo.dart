// Apoio dos testes que abrem os painéis das páginas de teste do web (`web/archboard-react/e2e/fase1`) com os dados
// falsos do protótipo (`prototype/fixtures.json`): a comparação web × Flutter (7.2) e os aparelhos (7.3).
import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:clock/clock.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

const pastaDoE2e = '../../web/archboard-react/e2e';

/// Um arquivo das páginas de teste do web (`web/archboard-react/e2e`).
Map<String, dynamic> lerDoE2e(String caminho) =>
    jsonDecode(File('$pastaDoE2e/$caminho').readAsStringSync()) as Map<String, dynamic>;

/// Os dados do servidor falso das páginas de teste do web (`e2e/fase1/servidor.ts`), a partir do protótipo.
Map<String, Object?> dadosDoPrototipo(Map<String, dynamic> fx, String dataset, Map<String, dynamic> params) {
  final filial = (fx['filiais'] as List).cast<Map>().where((f) => f['id'] == params['filial']).firstOrNull;
  final f = (filial?['fator'] as num?) ?? 1;
  final k = fx['kpis'] as Map<String, dynamic>;
  num valor(String kpi) => (k[kpi] as Map)['valor'] as num;
  num variacao(String kpi) => (k[kpi] as Map)['variacao'] as num;
  num anterior(num v, num variacao, bool pontos) => pontos ? v - variacao : v / (1 + variacao / 100);
  List<Map<String, Object?>> linhas(String chave, Map<String, Object?> Function(Map m) mapa) => [
    for (final r in fx[chave] as List) mapa(r as Map),
  ];
  switch (dataset) {
    case 'vendas.total':
      final pedidos = (valor('pedidos') * f).round();
      return {
        'fields': [
          {'field': 'total', 'unit': 'BRL'},
          {'field': 'totalAnterior', 'unit': 'BRL'},
          {'field': 'pedidos'},
          {'field': 'pedidosAnterior'},
          {'field': 'ticket', 'unit': 'BRL'},
          {'field': 'ticketAnterior', 'unit': 'BRL'},
          {'field': 'positivacao', 'unit': '%'},
          {'field': 'positivacaoAnterior', 'unit': '%'},
        ],
        'rows': [
          {
            'total': valor('faturamento') * f,
            'totalAnterior': anterior(valor('faturamento') * f, variacao('faturamento'), false),
            'pedidos': pedidos,
            'pedidosAnterior': anterior(pedidos, variacao('pedidos'), false),
            'ticket': valor('ticket'),
            'ticketAnterior': anterior(valor('ticket'), variacao('ticket'), false),
            'positivacao': valor('positivacao'),
            'positivacaoAnterior': anterior(valor('positivacao'), variacao('positivacao'), true),
          },
        ],
      };
    case 'vendas.por-dia':
      return {
        'fields': [
          {'field': 'dia'},
          {'field': 'valor', 'unit': 'BRL'},
        ],
        'rows': linhas('porDia', (d) => {'dia': d['dia'], 'valor': (d['valor'] as num) * f}),
      };
    case 'vendas.por-familia':
      return {
        'fields': [
          {'field': 'familia'},
          {'field': 'valor', 'unit': 'BRL'},
        ],
        'rows': linhas('porFamilia', (d) => {'familia': d['familia'], 'valor': (d['valor'] as num) * f}),
      };
    case 'vendas.por-vendedor':
      return {
        'fields': [
          {'field': 'vendedor'},
          {'field': 'total', 'unit': 'BRL'},
        ],
        'rows': linhas('ranking', (d) => {'vendedor': d['vendedor'], 'total': (d['total'] as num) * f}),
      };
    case 'metas.supervisor':
      return {
        'fields': [
          {'field': 'supervisor'},
          {'field': 'realizado', 'unit': 'BRL'},
          {'field': 'meta', 'unit': 'BRL'},
        ],
        'rows': linhas('metas', (d) => Map<String, Object?>.from(d)),
      };
    default:
      return {'fields': const [], 'rows': const []};
  }
}

http.Response _json(Object corpo) =>
    http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

/// Abre no [ArchBoardViewer] um painel das páginas de teste do web, com os dados do protótipo, na tela [tamanho]
/// (pixels lógicos) e na hora do lado web (29/11/2026, 10:00). Devolve o documento do painel.
///
/// Para o uso sem conexão (7.4): [guarda] é onde o visualizador grava; com [semRede] verdadeiro, toda chamada falha
/// como falta de rede; [pedidos] recebe cada chamada feita ao servidor; [token] é o do app. Cada abertura cria um
/// visualizador novo, como o app aberto de novo.
Future<Map<String, dynamic>> abrirPainelDoE2e(
  WidgetTester tester,
  String arquivo,
  Size tamanho, {
  double pixelRatio = 1,
  double escalaDoTexto = 1,
  GuardaLocal? guarda,
  bool Function()? semRede,
  List<http.Request>? pedidos,
  String token = 'tk',
  Duration intervaloDeReconexao = const Duration(seconds: 5),
}) async {
  final fx = jsonDecode(File('../../prototype/fixtures.json').readAsStringSync()) as Map<String, dynamic>;
  final painel = lerDoE2e(arquivo);
  final api = ArchBoardApi(
    baseUrl: 'https://erp.exemplo/api',
    token: ({bool renovar = false}) async => token,
    httpClient: MockClient((r) async {
      if (semRede?.call() ?? false) throw http.ClientException('sem rede');
      pedidos?.add(r);
      if (r.url.path.endsWith('/settings/viewer')) return _json(<String, Object?>{});
      if (r.url.path.contains('/releases')) {
        return _json({
          'id': painel['id'],
          'dashboardId': painel['id'],
          'number': 1,
          'datasets': const [],
          'document': painel,
        });
      }
      final corpo = jsonDecode(r.body) as Map<String, dynamic>;
      return _json(
        dadosDoPrototipo(fx, corpo['dataset'] as String, Map<String, dynamic>.from(corpo['params'] as Map? ?? {})),
      );
    }),
  );
  tester.view.physicalSize = tamanho * pixelRatio;
  tester.view.devicePixelRatio = pixelRatio;
  tester.platformDispatcher.textScaleFactorTestValue = escalaDoTexto;
  addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
  addTearDown(tester.view.reset);
  await withClock(Clock.fixed(DateTime(2026, 11, 29, 10)), () async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ArchBoardViewer(
            key: UniqueKey(),
            api: api,
            releaseId: '${painel['id']}',
            guarda: guarda,
            intervaloDeReconexao: intervaloDeReconexao,
          ),
        ),
      ),
    );
    for (var i = 0; i < 10; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  });
  return painel;
}
