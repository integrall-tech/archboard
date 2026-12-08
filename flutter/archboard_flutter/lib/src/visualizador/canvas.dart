/// Canvas livre no visualizador (tarefa 2.3; ADR-004; spec canvas-layout e flutter-viewer, "Layout adaptado ao
/// aparelho"), como o `canvas.tsx` do web. A tela tem tamanho fixo em pixels e é escalada para caber na área com o
/// ajuste do painel (`contain` preserva a proporção); os widgets ficam em posição absoluta, com rotação e camada.
library;

import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../modelo/painel.g.dart';

enum Ajuste { contain, cover, stretch }

/// Tamanho padrão da tela quando o painel não informa (ADR-004).
const telaPadrao = Size(1920, 1080);

Ajuste ajusteDe(String? fit) => switch (fit) { 'cover' => Ajuste.cover, 'stretch' => Ajuste.stretch, _ => Ajuste.contain };

/// Escala horizontal e vertical da tela na área. Sem altura conhecida (infinita ou 0), vale a largura.
({double sx, double sy}) escalaDoCanvas(Ajuste ajuste, Size tela, Size area) {
  final sx = area.width / tela.width;
  if (!area.height.isFinite || area.height <= 0) return (sx: sx, sy: sx);
  final sy = area.height / tela.height;
  if (ajuste == Ajuste.stretch) return (sx: sx, sy: sy);
  final s = ajuste == Ajuste.cover ? math.max(sx, sy) : math.min(sx, sy);
  return (sx: s, sy: s);
}

/// Widgets que o canvas desenha: não ocultos, de topo, fora de popup e com posição em pixels; na ordem da camada. Com
/// [soDoTopo] falso, também os filhos de estruturas e os grupos de popup.
List<DashboardWidget> widgetsDoCanvas(List<DashboardWidget> widgets, {bool soDoTopo = true}) {
  final lista = widgets
      .where((w) =>
          w.hidden != true && (!soDoTopo || (w.popupOnly != true && w.parent == null)) && w.placement.x != null)
      .toList();
  // Ordenação estável: mesma camada fica na ordem do documento, como no CSS.
  final indice = {for (var i = 0; i < lista.length; i++) lista[i].id: i};
  lista.sort((a, b) {
    final z = (a.placement.z ?? 0).compareTo(b.placement.z ?? 0);
    return z != 0 ? z : indice[a.id]!.compareTo(indice[b.id]!);
  });
  return lista;
}

/// Fundo do painel: uma cor ou um gradiente linear (RFC-003, seção 6). O ângulo segue o CSS: 180° vai de cima
/// para baixo.
({Color? cor, Gradient? gradiente}) fundoDoPainel(Object? fundo, Color? Function(String) cor) {
  if (fundo is String && fundo.isNotEmpty) return (cor: cor(fundo), gradiente: null);
  if (fundo is Map) {
    final cores = [
      for (final c in (fundo['stops'] is List ? fundo['stops'] as List : const []))
        if (c is String && c.isNotEmpty) cor(c),
    ].whereType<Color>().toList();
    if (fundo['type'] == 'linear' && cores.length >= 2) {
      final angulo = (fundo['angle'] is num ? (fundo['angle'] as num).toDouble() : 180) * math.pi / 180;
      final fim = Alignment(math.sin(angulo), -math.cos(angulo));
      return (cor: null, gradiente: LinearGradient(begin: -fim, end: fim, colors: cores));
    }
    if (cores.length == 1) return (cor: cores.first, gradiente: null);
  }
  return (cor: null, gradiente: null);
}

/// Tela fixa escalada na área disponível: `contain` centraliza, `cover` corta pelo centro, `stretch` ocupa tudo. Sem
/// altura limitada (dentro de rolagem), a altura acompanha a largura.
class TelaFixa extends StatelessWidget {
  const TelaFixa({
    super.key,
    required this.tela,
    required this.ajuste,
    required this.itens,
    required this.celula,
    this.fundo,
    this.gradiente,
  });

  final Size tela;
  final Ajuste ajuste;
  final List<DashboardWidget> itens;
  final Widget Function(DashboardWidget w) celula;
  final Color? fundo;
  final Gradient? gradiente;

  @override
  Widget build(BuildContext context) => LayoutBuilder(builder: (context, limites) {
        final area = Size(limites.maxWidth, limites.maxHeight);
        final (:sx, :sy) = escalaDoCanvas(ajuste, tela, area);
        final largura = area.width;
        final altura = area.height.isFinite && area.height > 0 ? area.height : tela.height * sy;
        return SizedBox(
          key: const ValueKey('archboard-canvas'),
          width: largura,
          height: altura,
          child: ClipRect(
            child: Stack(children: [
              Positioned(
                left: (largura - tela.width * sx) / 2,
                top: (altura - tela.height * sy) / 2,
                width: tela.width,
                height: tela.height,
                child: Transform(
                  key: const ValueKey('archboard-canvas-stage'),
                  transform: Matrix4.diagonal3Values(sx, sy, 1),
                  child: DecoratedBox(
                    decoration: BoxDecoration(color: fundo, gradient: gradiente),
                    child: Stack(clipBehavior: Clip.none, children: [
                      for (final w in itens) itemDoCanvas(w, celula),
                    ]),
                  ),
                ),
              ),
            ]),
          ),
        );
      });
}

/// Um widget na posição em pixels, com rotação em graus em volta do centro.
Widget itemDoCanvas(DashboardWidget w, Widget Function(DashboardWidget w) celula) => Positioned(
      key: ValueKey('canvas-item-${w.id}'),
      left: (w.placement.x ?? 0).toDouble(),
      top: (w.placement.y ?? 0).toDouble(),
      width: (w.placement.w ?? 100).toDouble(),
      height: (w.placement.h ?? 100).toDouble(),
      child: (w.placement.rotation ?? 0) == 0
          ? celula(w)
          : Transform.rotate(angle: w.placement.rotation! * math.pi / 180, child: celula(w)),
    );

/// Os filhos de uma estrutura no canvas: pixels relativos ao pai (ADR-022, item 7), na ordem da camada.
class CanvasInterno extends StatelessWidget {
  const CanvasInterno({super.key, required this.itens, required this.celula});
  final List<DashboardWidget> itens;
  final Widget Function(DashboardWidget w) celula;

  @override
  Widget build(BuildContext context) =>
      Stack(clipBehavior: Clip.hardEdge, children: [for (final w in widgetsDoCanvas(itens, soDoTopo: false)) itemDoCanvas(w, celula)]);
}
