// Tarefa 7.2: comparação web × Flutter das telas `viewer` e `display`. O web grava os valores visíveis de cada
// widget em `web/archboard-react/e2e/comparacao/valores-web.json` (teste `e2e/comparacao/flutter.spec.ts`); aqui, os
// mesmos painéis (`e2e/fase1/painel.json` e `telao.json`), com os mesmos dados do protótipo e a mesma hora, têm de
// mostrar os mesmos valores.

import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoio/prototipo.dart';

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
  final web = lerDoE2e('comparacao/valores-web.json');

  test('o arquivo do web traz as duas telas', () {
    expect(web.keys, containsAll(['viewer', 'display']));
  });

  for (final (tela, arquivo, tamanho) in [
    ('viewer', 'fase1/painel.json', const Size(1280, 1600)),
    ('display', 'fase1/telao.json', const Size(1920, 1080)),
  ]) {
    testWidgets('tela $tela: os mesmos valores do web em cada widget', (tester) async {
      final painel = await abrirPainelDoE2e(tester, arquivo, tamanho);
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
