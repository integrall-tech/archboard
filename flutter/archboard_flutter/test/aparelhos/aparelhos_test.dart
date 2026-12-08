// Tarefa 7.3: os painéis das páginas de teste do web, com os dados do protótipo, em tela pequena, tablet e TV. Em cada
// aparelho: nada estoura (um estouro de layout falha o teste), nenhum widget sai da tela na horizontal nem se sobrepõe
// a outro; a grade usa o breakpoint da largura (spec flutter-viewer, "Layout adaptado ao aparelho") e o telão em
// canvas escala preservando a proporção.
import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoio/prototipo.dart';

/// Tamanhos em pixels lógicos, com a densidade de cada aparelho.
const aparelhos = [
  (nome: 'celular pequeno', tamanho: Size(320, 568), densidade: 2.0),
  (nome: 'celular', tamanho: Size(390, 844), densidade: 3.0),
  (nome: 'celular deitado', tamanho: Size(844, 390), densidade: 3.0),
  (nome: 'tablet em retrato', tamanho: Size(800, 1280), densidade: 2.0),
  (nome: 'tablet deitado', tamanho: Size(1280, 800), densidade: 2.0),
  (nome: 'TV Full HD', tamanho: Size(1920, 1080), densidade: 1.0),
  (nome: 'TV 4K', tamanho: Size(1920, 1080), densidade: 2.0),
];

/// O breakpoint esperado pela largura, com os do painel (os padrões do web): abaixo do `xs`, uma coluna.
String breakpointDe(double largura) => switch (largura) {
  >= 1200 => 'lg',
  >= 996 => 'md',
  >= 768 => 'sm',
  >= 480 => 'xs',
  _ => 'uma coluna',
};

Rect _area(WidgetTester tester, Finder f) => tester.getRect(f);

/// As células de primeiro nível da grade (fora de abas, contêiner e carrossel), na ordem da tela.
List<(String, Rect)> _celulasDaGrade(WidgetTester tester, Map<String, dynamic> painel) {
  final grade = find.byKey(const ValueKey('archboard-grid'));
  final filhos = {
    for (final w in painel['widgets'] as List)
      if ((w as Map)['parent'] == null) w['id'] as String,
  };
  return [
    for (final id in filhos)
      if (find.descendant(of: grade, matching: find.byKey(ValueKey('cell-$id'))).evaluate().isNotEmpty)
        (id, _area(tester, find.byKey(ValueKey('cell-$id')).first)),
  ];
}

void _semSobreposicao(List<(String, Rect)> celulas, String onde) {
  for (var i = 0; i < celulas.length; i++) {
    for (var j = i + 1; j < celulas.length; j++) {
      final r = celulas[i].$2.intersect(celulas[j].$2);
      expect(r.width > 0.5 && r.height > 0.5, isFalse, reason: '$onde: ${celulas[i].$1} sobre ${celulas[j].$1}');
    }
  }
}

void main() {
  for (final a in aparelhos) {
    final onde = '${a.nome} (${a.tamanho.width.toInt()}x${a.tamanho.height.toInt()})';

    for (final arquivo in ['fase1/painel.json', 'fase1/estruturas.json']) {
      testWidgets('$onde: grade de $arquivo no breakpoint ${breakpointDe(a.tamanho.width)}', (tester) async {
        final painel = await abrirPainelDoE2e(tester, arquivo, a.tamanho, pixelRatio: a.densidade);
        final celulas = _celulasDaGrade(tester, painel);
        expect(celulas, isNotEmpty);
        for (final (id, r) in celulas) {
          expect(r.left >= -0.5 && r.right <= a.tamanho.width + 0.5, isTrue, reason: '$onde: $id fora da tela ($r)');
          expect(r.height, greaterThan(40), reason: '$onde: $id sem altura');
        }
        _semSobreposicao(celulas, onde);
        final larguraUtil =
            celulas.map((c) => c.$2.right).reduce((x, y) => x > y ? x : y) -
            celulas.map((c) => c.$2.left).reduce((x, y) => x < y ? x : y);
        if (breakpointDe(a.tamanho.width) == 'uma coluna') {
          // Uma coluna: cada widget na largura toda, um embaixo do outro.
          for (final (id, r) in celulas) {
            expect(r.width, moreOrLessEquals(larguraUtil, epsilon: 1), reason: '$onde: $id não ocupa a largura');
          }
        } else {
          // Com colunas (o painel só declara o lg): os KPIs ficam lado a lado, na mesma linha.
          final kpis = celulas.where((c) => c.$1.startsWith('kpi-')).map((c) => c.$2).toList();
          if (kpis.length > 1 && arquivo.endsWith('painel.json')) {
            expect(kpis.map((r) => r.top).toSet(), hasLength(1), reason: '$onde: KPIs fora da mesma linha');
          }
        }
        expect(tester.takeException(), isNull);
      });
    }

    testWidgets('$onde: telão em canvas cabe na tela com a proporção de 16:9', (tester) async {
      await abrirPainelDoE2e(tester, 'fase1/telao.json', a.tamanho, pixelRatio: a.densidade);
      // O conteúdo do palco, já escalado (a caixa do próprio Transform é a de antes da escala).
      final palco = _area(
        tester,
        find
            .descendant(of: find.byKey(const ValueKey('archboard-canvas-stage')), matching: find.byType(DecoratedBox))
            .first,
      );
      expect(palco.width / palco.height, moreOrLessEquals(1920 / 1080, epsilon: 0.01), reason: '$onde: $palco');
      expect(palco.left >= -0.5 && palco.right <= a.tamanho.width + 0.5, isTrue, reason: '$onde: palco fora ($palco)');
      // contain: ocupa a largura ou a altura disponível.
      final canvas = _area(tester, find.byKey(const ValueKey('archboard-canvas')));
      expect(
        (palco.width - canvas.width).abs() < 1 || (palco.height - canvas.height).abs() < 1,
        isTrue,
        reason: '$onde: palco $palco no canvas $canvas',
      );
      for (final id in ['titulo-telao', 'kpi-faturamento', 'chart-por-dia', 'ranking-vendedores', 'gauge-meta']) {
        final r = _area(tester, find.byKey(ValueKey('canvas-item-$id')));
        expect(
          palco.inflate(0.5).contains(r.topLeft) && palco.inflate(0.5).contains(r.bottomRight),
          isTrue,
          reason: '$onde: $id fora do palco',
        );
      }
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('celular pequeno com a fonte do sistema ampliada (130%): nada estoura', (tester) async {
    final painel = await abrirPainelDoE2e(
      tester,
      'fase1/painel.json',
      const Size(320, 568),
      pixelRatio: 2,
      escalaDoTexto: 1.3,
    );
    final celulas = _celulasDaGrade(tester, painel);
    _semSobreposicao(celulas, 'fonte ampliada');
    expect(find.textContaining('1.284.300'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('o visualizador reage à rotação do aparelho: do retrato (uma coluna) para deitado (colunas)', (
    tester,
  ) async {
    final painel = await abrirPainelDoE2e(tester, 'fase1/painel.json', const Size(390, 844), pixelRatio: 3);
    final antes = {for (final (id, r) in _celulasDaGrade(tester, painel)) id: r};
    expect(antes['kpi-pedidos']!.top, greaterThan(antes['kpi-faturamento']!.bottom - 1));
    tester.view.physicalSize = const Size(844, 390) * 3;
    await tester.pumpAndSettle();
    final depois = {for (final (id, r) in _celulasDaGrade(tester, painel)) id: r};
    expect(depois['kpi-pedidos']!.top, depois['kpi-faturamento']!.top);
    expect(find.byType(ArchBoardViewer), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
