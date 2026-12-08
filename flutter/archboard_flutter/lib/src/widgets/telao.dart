/// Widgets de telão (tarefa 3.5; RFC-003, seção 4.1): `panel-title`, `frame` e `backdrop`, como os do web
/// (`widgets/telao`). Sem dados e sem a moldura de cartão, nos dois modos de layout.
library;

import 'dart:async';
import 'dart:math' as math;

import 'package:clock/clock.dart';
import 'package:flutter/material.dart';

import '../visualizador/canvas.dart';
import '../visualizador/tema.dart';
import 'contrato.dart';
import 'conteudo.dart';

double? _numero(Object? v) => v is num ? v.toDouble() : null;

// ── panel-title ──────────────────────────────────────────────────────────────

/// Tamanho da fonte do título, como no web: ocupa a altura sem passar da largura (com o relógio ao lado, sobra
/// menos). Cada caractere ocupa cerca de 0,55 da fonte.
double fonteDoTitulo(Size area, String titulo, {required bool subtitulo, required bool relogio}) {
  final larguraTexto = area.width * (relogio ? 0.68 : 0.94) - 32;
  final pelaAltura = area.height * (subtitulo ? 0.42 : 0.55);
  final pelaLargura = larguraTexto / math.max(6, titulo.length * 0.55);
  return math.max(14, math.min(math.min(pelaAltura, 96), pelaLargura)).roundToDouble();
}

class _TituloDoPainel extends StatefulWidget {
  const _TituloDoPainel(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_TituloDoPainel> createState() => _TituloDoPainelState();
}

/// Com o relógio, atualiza na virada de cada minuto.
class _TituloDoPainelState extends State<_TituloDoPainel> {
  var _agora = clock.now();
  Timer? _timer;

  bool get _relogio => widget.ctx.props['clock'] == true;

  @override
  void initState() {
    super.initState();
    _agendar();
  }

  @override
  void didUpdateWidget(_TituloDoPainel antigo) {
    super.didUpdateWidget(antigo);
    if (antigo.ctx.props['clock'] != widget.ctx.props['clock']) _agendar();
  }

  void _agendar() {
    _timer?.cancel();
    if (!_relogio) return;
    final d = clock.now();
    final espera = 60000 - (d.second * 1000 + d.millisecond);
    _timer = Timer(Duration(milliseconds: espera < 50 ? 50 : espera), () {
      if (!mounted) return;
      setState(() => _agora = clock.now());
      _agendar();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final tema = TemaDoPainelEscopo.of(context);
    final ctx = widget.ctx;
    final titulo = ctx.texto('title') ?? '';
    final subtitulo = ctx.texto('subtitle') ?? '';
    final alinhamento = switch (ctx.props['align']) {
      'center' => (texto: TextAlign.center, coluna: CrossAxisAlignment.center),
      'right' => (texto: TextAlign.right, coluna: CrossAxisAlignment.end),
      _ => (texto: TextAlign.left, coluna: CrossAxisAlignment.start),
    };
    return LayoutBuilder(builder: (context, c) {
      final fonte = fonteDoTitulo(Size(c.maxWidth, c.maxHeight), titulo, subtitulo: subtitulo.isNotEmpty, relogio: _relogio);
      return Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16),
        child: Row(children: [
          Expanded(
            child: Column(mainAxisAlignment: MainAxisAlignment.center, crossAxisAlignment: alinhamento.coluna, children: [
              Semantics(
                header: true,
                child: Text(titulo,
                    key: const ValueKey('panel-title-text'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: alinhamento.texto,
                    style: TextStyle(color: tema.texto, fontSize: fonte, fontWeight: FontWeight.w700, height: 1.1)),
              ),
              if (subtitulo.isNotEmpty)
                Text(subtitulo,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    textAlign: alinhamento.texto,
                    style: TextStyle(color: tema.secundario, fontSize: math.max(12, (fonte * 0.42).roundToDouble()), height: 1.2)),
            ]),
          ),
          if (_relogio)
            Text(textoDaDataHora(_agora, ctx.idioma).hora,
                key: const ValueKey('panel-title-clock'),
                style: TextStyle(
                    color: tema.texto,
                    fontSize: (fonte * 0.8).roundToDouble(),
                    fontWeight: FontWeight.w600,
                    fontFeatures: const [FontFeature.tabularFigures()])),
        ]),
      );
    });
  }
}

Widget _tituloDoPainel(BuildContext context, ContextoDoWidget ctx) => _TituloDoPainel(ctx);

// ── frame ────────────────────────────────────────────────────────────────────

Widget _moldura(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final titulo = ctx.texto('title');
  final cor = ctx.props['borderColor'] is String ? corDeHex(ctx.props['borderColor'] as String) : null;
  return DecoratedBox(
    key: const ValueKey('frame-box'),
    decoration: BoxDecoration(
      border: Border.all(color: cor ?? tema.borda, width: math.max(0, _numero(ctx.props['borderWidth']) ?? 2)),
      borderRadius: BorderRadius.circular(math.max(0, _numero(ctx.props['radius']) ?? 12)),
    ),
    child: Align(
      alignment: Alignment.topLeft,
      child: titulo == null || titulo.isEmpty
          ? const SizedBox.expand()
          : Padding(
              padding: const EdgeInsets.fromLTRB(12, 6, 12, 0),
              child: Text(titulo,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(color: tema.secundario, fontSize: 14, fontWeight: FontWeight.w600)),
            ),
    ),
  );
}

// ── backdrop ─────────────────────────────────────────────────────────────────

/// Preenchimento padrão do `backdrop`, o mesmo do web.
const preenchimentoPadrao = {
  'type': 'linear',
  'angle': 135,
  'stops': ['#0b1d2a', '#081318'],
};

Widget _fundo(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final f = fundoDoPainel(ctx.props.containsKey('fill') ? ctx.props['fill'] : preenchimentoPadrao, corDeHex);
  final opacidade = (_numero(ctx.props['opacity']) ?? 1).clamp(0.0, 1.0);
  // Decorativo: fica fora da árvore de acessibilidade, como o `aria-hidden` do web.
  return ExcludeSemantics(
    child: Opacity(
      key: const ValueKey('backdrop-fill'),
      opacity: opacidade,
      child: DecoratedBox(
        decoration: BoxDecoration(color: f.gradiente == null ? (f.cor ?? tema.fundo) : null, gradient: f.gradiente),
        child: const SizedBox.expand(),
      ),
    ),
  );
}

const _categoria = 'screen';

/// Os widgets de telão com versão nativa.
const telao = [
  DefinicaoDeWidget(tipo: 'panel-title', usaDados: false, categoria: _categoria, semMoldura: true, construir: _tituloDoPainel),
  DefinicaoDeWidget(tipo: 'frame', usaDados: false, categoria: _categoria, semMoldura: true, construir: _moldura),
  DefinicaoDeWidget(tipo: 'backdrop', usaDados: false, categoria: _categoria, semMoldura: true, construir: _fundo),
];
