// Tarefa 7.2: comparação web × Flutter das telas `viewer` e `display`. O web grava os valores visíveis de cada
// widget em `web/archboard-react/e2e/comparacao/valores-web.json` (teste `e2e/comparacao/flutter.spec.ts`); aqui, os
// mesmos painéis (`e2e/fase1/painel.json` e `telao.json`), com os mesmos dados do protótipo e a mesma hora, têm de
// mostrar os mesmos valores. As diferenças conhecidas, com o motivo, estão em [diferencas].
import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:clock/clock.dart';
import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

const _e2e = '../../web/archboard-react/e2e';

Map<String, dynamic> _ler(String caminho) =>
    jsonDecode(File('$_e2e/$caminho').readAsStringSync()) as Map<String, dynamic>;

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

String _espaco(String s) => s.replaceAll(RegExp('[\u00a0\u202f]'), ' ').replaceAll(RegExp(r'\s+'), ' ').trim();

Finder _celula(String id) => find.byKey(ValueKey('cell-$id'));

/// Os textos visíveis de uma célula, na ordem da árvore, mais os que o `fl_chart` desenha no canvas: os rótulos das
/// fatias (pizza e rosca) e os rótulos fixos das barras (percentual da meta), lidos dos dados do próprio gráfico.
List<String> textosDe(WidgetTester tester, String id) {
  final textos = [
    for (final r in tester.widgetList<RichText>(find.descendant(of: _celula(id), matching: find.byType(RichText))))
      _espaco(r.text.toPlainText()),
  ];
  for (final p in tester.widgetList<PieChart>(find.descendant(of: _celula(id), matching: find.byType(PieChart)))) {
    textos.addAll([
      for (final s in p.data.sections)
        if (s.showTitle) _espaco(s.title),
    ]);
  }
  for (final b in tester.widgetList<BarChart>(find.descendant(of: _celula(id), matching: find.byType(BarChart)))) {
    final dica = b.data.barTouchData.touchTooltipData;
    for (final (gi, g) in b.data.barGroups.indexed) {
      for (final ri in g.showingTooltipIndicators) {
        textos.add(_espaco(dica.getTooltipItem(g, gi, g.barRods[ri], ri)?.text ?? ''));
      }
    }
  }
  return textos.where((s) => s.isNotEmpty).toList();
}

/// Rótulos de eixo: marcas de valor ("R$ 20 mil", "R$ 0") e categorias. Cada biblioteca escolhe as próprias marcas
/// (o ECharts e o `fl_chart` têm passos diferentes) e quantas categorias cabem; por isso, no app, cada rótulo de eixo
/// tem de existir no web, mas o app pode mostrar menos.
final _marcaDeValor = RegExp(r'^(R\$ )?-?[\d.,]+( mil| mi)?%?$');

void main() {
  final fx = jsonDecode(File('../../prototype/fixtures.json').readAsStringSync()) as Map<String, dynamic>;
  final web = _ler('comparacao/valores-web.json');

  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Future<Map<String, dynamic>> abrir(WidgetTester tester, String arquivo, Size tamanho) async {
    final painel = _ler(arquivo);
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
        if (r.url.path.contains('/releases')) {
          return json({
            'id': painel['id'],
            'dashboardId': painel['id'],
            'number': 1,
            'datasets': const [],
            'document': painel,
          });
        }
        final corpo = jsonDecode(r.body) as Map<String, dynamic>;
        return json(
          dadosDoPrototipo(fx, corpo['dataset'] as String, Map<String, dynamic>.from(corpo['params'] as Map? ?? {})),
        );
      }),
    );
    tester.view.physicalSize = tamanho;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    // A mesma hora do lado web (29/11/2026, 10:00).
    await withClock(Clock.fixed(DateTime(2026, 11, 29, 10)), () async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: ArchBoardViewer(api: api, releaseId: '${painel['id']}'),
          ),
        ),
      );
      for (var i = 0; i < 10; i++) {
        await tester.pump(const Duration(milliseconds: 100));
      }
    });
    return painel;
  }

  test('o arquivo do web traz as duas telas', () {
    expect(web.keys, containsAll(['viewer', 'display']));
  });

  for (final (tela, arquivo, tamanho) in [
    ('viewer', 'fase1/painel.json', const Size(1280, 1600)),
    ('display', 'fase1/telao.json', const Size(1920, 1080)),
  ]) {
    testWidgets('tela $tela: os mesmos valores do web em cada widget', (tester) async {
      final painel = await abrir(tester, arquivo, tamanho);
      final tipos = {for (final w in painel['widgets'] as List) (w as Map)['id']: w['type']};
      final esperado = (web[tela] as Map).cast<String, List<dynamic>>();
      expect(esperado.keys.toSet(), tipos.keys.toSet(), reason: 'o web mostra todos os widgets do painel');
      for (final MapEntry(key: id, value: linhasDoWeb) in esperado.entries) {
        final doWeb = linhasDoWeb.cast<String>();
        final doApp = textosDe(tester, id);
        if (const {'line', 'area', 'column', 'bar', 'stacked', 'grouped', 'combo'}.contains(tipos[id])) {
          final categorias = {
            for (final r in linhasDoWeb)
              if (r is String && !_marcaDeValor.hasMatch(r)) r,
          };
          bool eixo(String s) => _marcaDeValor.hasMatch(s) || categorias.contains(s);
          // Título, legenda e rótulos: tudo o que o web mostra fora dos eixos aparece no app.
          final fora = doWeb.where((s) => !_marcaDeValor.hasMatch(s) || s.endsWith('%'));
          expect(doApp, containsAll(fora.where((s) => !RegExp(r'^\d+$').hasMatch(s))), reason: '$tela, $id: $doApp');
          // Eixos: o app mostra marcas e categorias que o web também mostra.
          expect(
            doApp.where(eixo).toSet().difference(doWeb.toSet()),
            isEmpty,
            reason: '$tela, $id: eixo do app fora do web',
          );
          expect(doApp.where(eixo), isNotEmpty, reason: '$tela, $id: sem eixo');
        } else if (const {'pie', 'donut'}.contains(tipos[id])) {
          expect(doApp.toSet(), doWeb.toSet(), reason: '$tela, $id');
        } else {
          expect(doApp, doWeb, reason: '$tela, $id');
        }
      }
    });
  }
}
