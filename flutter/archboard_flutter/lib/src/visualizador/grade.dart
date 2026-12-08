/// Layout em grade responsivo (ADR-004; ADR-014, item 5), com as regras do visualizador web: cada breakpoint usa o
/// `placement` dele, ou o do breakpoint maior mais próximo, ou o do menor; abaixo do `xs`, uma coluna empilha os
/// widgets na ordem de leitura do maior layout que o painel define.
library;

import '../modelo/painel.g.dart';

const ordemDosBreakpoints = ['lg', 'md', 'sm', 'xs'];

/// Breakpoint abaixo do `xs`: uma coluna. Nome interno, não vai para o documento.
const empilhado = 'stack';

const breakpointsPadrao = {'lg': 1200, 'md': 996, 'sm': 768, 'xs': 480};
const colunasPadrao = 24;
const alturaDaLinhaPadrao = 16;
const espacoPadrao = 8;

/// Uma célula da grade, em colunas e linhas.
class ItemDaGrade {
  const ItemDaGrade(this.id, this.x, this.y, this.w, this.h);
  final String id;
  final int x, y, w, h;

  @override
  bool operator ==(Object other) =>
      other is ItemDaGrade && other.id == id && other.x == x && other.y == y && other.w == w && other.h == h;

  @override
  int get hashCode => Object.hash(id, x, y, w, h);

  @override
  String toString() => 'ItemDaGrade($id, $x, $y, $w, $h)';
}

/// A grade de um painel, por breakpoint.
class Grade {
  const Grade({required this.breakpoints, required this.colunas, required this.itens, required this.alturaDaLinha, required this.espaco});

  /// Largura mínima de cada breakpoint; [empilhado] é 0.
  final Map<String, int> breakpoints;
  final int colunas;
  final Map<String, List<ItemDaGrade>> itens;
  final int alturaDaLinha;
  final int espaco;

  /// Colunas do breakpoint: [colunas], ou 1 empilhado.
  int colunasDe(String breakpoint) => breakpoint == empilhado ? 1 : colunas;

  /// Breakpoint ativo para a largura disponível.
  String breakpointPara(double largura) {
    for (final bp in ordemDosBreakpoints) {
      if (largura >= breakpoints[bp]!) return bp;
    }
    return empilhado;
  }
}

GridCell? _celula(DashboardWidget w, String bp) {
  GridCell? de(String b) => switch (b) {
        'lg' => w.placement.lg,
        'md' => w.placement.md,
        'sm' => w.placement.sm,
        _ => w.placement.xs,
      };
  final propria = de(bp);
  if (propria != null) return propria;
  final i = ordemDosBreakpoints.indexOf(bp);
  for (var j = i - 1; j >= 0; j--) {
    final c = de(ordemDosBreakpoints[j]);
    if (c != null) return c;
  }
  for (var j = i + 1; j < ordemDosBreakpoints.length; j++) {
    final c = de(ordemDosBreakpoints[j]);
    if (c != null) return c;
  }
  return null;
}

int _limite(num? n, int min, int max, int padrao) => n == null || !n.isFinite ? padrao : n.round().clamp(min, max);

bool _temPosicao(DashboardWidget w) => ordemDosBreakpoints.any((bp) => _celulaPropria(w, bp) != null);

GridCell? _celulaPropria(DashboardWidget w, String bp) => switch (bp) {
      'lg' => w.placement.lg,
      'md' => w.placement.md,
      'sm' => w.placement.sm,
      _ => w.placement.xs,
    };

/// Widgets visíveis em grade: não ocultos, fora de grupo de popup, com posição em algum breakpoint. Com
/// [soDoTopo] falso, também os filhos de estruturas e os grupos de popup (os que pedem dados).
List<DashboardWidget> widgetsDaGrade(List<DashboardWidget> widgets, {bool soDoTopo = true}) => widgets
    .where((w) => w.hidden != true && (!soDoTopo || (w.popupOnly != true && w.parent == null)) && _temPosicao(w))
    .toList();

Grade montarGrade(Layout layout, List<DashboardWidget> widgets) {
  final colunas = _limite(layout.columns, 1, 96, colunasPadrao);
  final breakpoints = Map<String, int>.from(breakpointsPadrao);
  final declarados = layout.breakpoints;
  if (declarados != null) {
    final valores = {'lg': declarados.lg, 'md': declarados.md, 'sm': declarados.sm, 'xs': declarados.xs};
    valores.forEach((bp, v) {
      if (v != null && v > 0) breakpoints[bp] = v;
    });
  }
  // Quem chama escolhe os widgets (os de topo, ou os filhos de uma estrutura); aqui saem os ocultos e sem posição.
  final visiveis = widgetsDaGrade(widgets, soDoTopo: false);
  final itens = <String, List<ItemDaGrade>>{};
  for (final bp in ordemDosBreakpoints) {
    itens[bp] = [
      for (final w in visiveis)
        () {
          final c = _celula(w, bp)!;
          final largura = _limite(c.w, 1, colunas, colunas);
          return ItemDaGrade(w.id, _limite(c.x, 0, colunas - largura, 0), _limite(c.y, 0, 1000000, 0), largura,
              _limite(c.h, 1, 10000, 1));
        }(),
    ];
  }
  final maior = ordemDosBreakpoints.firstWhere((bp) => visiveis.any((w) => _celulaPropria(w, bp) != null), orElse: () => 'lg');
  final leitura = [...itens[maior]!]..sort((a, b) => a.y != b.y ? a.y.compareTo(b.y) : a.x.compareTo(b.x));
  var y = 0;
  itens[empilhado] = [
    for (final it in leitura)
      () {
        final item = ItemDaGrade(it.id, 0, y, 1, it.h);
        y += it.h;
        return item;
      }(),
  ];
  return Grade(
    breakpoints: {...breakpoints, empilhado: 0},
    colunas: colunas,
    itens: itens,
    alturaDaLinha: _limite(layout.rowHeight, 1, 1000, alturaDaLinhaPadrao),
    espaco: _limite(layout.gap, 0, 200, espacoPadrao),
  );
}
