/// Conteúdo (tarefa 3.4; RFC-003, seção 4.1; ADR-014): `rich-text`, `date-time`, `marquee` e `image`, como os do web
/// (`widgets/conteudo`). Sem dataset. O `iframe` não tem versão nativa (ADR-014).
library;

import 'dart:async';
import 'dart:typed_data';

import 'package:clock/clock.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';

Widget? _titulo(ContextoDoWidget ctx, TemaDoPainel tema) {
  final t = ctx.texto('title');
  return t == null
      ? null
      : Text(t, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.secundario, fontSize: 13));
}

// ── rich-text ────────────────────────────────────────────────────────────────

/// Um bloco do markdown restrito (spec widgets, "Texto rico sem código de autor").
sealed class BlocoDeTexto {
  const BlocoDeTexto();
}

class Titulo extends BlocoDeTexto {
  const Titulo(this.nivel, this.texto);
  final int nivel;
  final String texto;
}

class Paragrafo extends BlocoDeTexto {
  const Paragrafo(this.texto);
  final String texto;
}

class Lista extends BlocoDeTexto {
  const Lista(this.ordenada, this.itens);
  final bool ordenada;
  final List<String> itens;
}

final _cabecalho = RegExp(r'^(#{1,3})\s+(.*)$');
final _marcador = RegExp(r'^[-*]\s+(.*)$');
final _numerado = RegExp(r'^\d+[.)]\s+(.*)$');

/// Títulos (`#` a `###`), parágrafos e listas, com as regras do `parseBlocks` do web.
List<BlocoDeTexto> blocosDoMarkdown(String fonte) {
  final blocos = <BlocoDeTexto>[];
  var paragrafo = <String>[];
  ({bool ordenada, List<String> itens})? lista;
  void fechar() {
    if (paragrafo.isNotEmpty) blocos.add(Paragrafo(paragrafo.join(' ')));
    if (lista != null) blocos.add(Lista(lista!.ordenada, lista!.itens));
    paragrafo = [];
    lista = null;
  }

  for (final bruta in fonte.replaceAll(RegExp(r'\r\n?'), '\n').split('\n')) {
    final linha = bruta.trim();
    if (linha.isEmpty) {
      fechar();
      continue;
    }
    final h = _cabecalho.firstMatch(linha);
    if (h != null) {
      fechar();
      blocos.add(Titulo(h[1]!.length, h[2]!));
      continue;
    }
    final ul = _marcador.firstMatch(linha);
    final ol = _numerado.firstMatch(linha);
    if (ul != null || ol != null) {
      final ordenada = ol != null;
      if (paragrafo.isNotEmpty || (lista != null && lista!.ordenada != ordenada)) fechar();
      lista ??= (ordenada: ordenada, itens: <String>[]);
      lista!.itens.add((ul ?? ol)![1]!);
      continue;
    }
    if (lista != null) fechar();
    paragrafo.add(linha);
  }
  fechar();
  return blocos;
}

/// Só `https` vira link; outro esquema fica como texto.
Uri? linkSeguro(String href) {
  final u = Uri.tryParse(href);
  return u != null && u.scheme == 'https' && u.host.isNotEmpty ? u : null;
}

final _inline = RegExp(r'\*\*(.+?)\*\*|\*(.+?)\*|_(.+?)_|\[([^\]]+)\]\(([^)\s]+)\)');

/// Negrito, itálico e links `https` como trechos de texto. Nada é interpretado como código.
List<InlineSpan> trechosDoTexto(String texto, {required TextStyle link, GestureRecognizer? Function(Uri)? aoTocar}) {
  final saida = <InlineSpan>[];
  var ultimo = 0;
  for (final m in _inline.allMatches(texto)) {
    if (m.start > ultimo) saida.add(TextSpan(text: texto.substring(ultimo, m.start)));
    if (m[1] != null) {
      saida.add(TextSpan(
          style: const TextStyle(fontWeight: FontWeight.w700), children: trechosDoTexto(m[1]!, link: link, aoTocar: aoTocar)));
    } else if (m[2] != null || m[3] != null) {
      saida.add(TextSpan(
          style: const TextStyle(fontStyle: FontStyle.italic),
          children: trechosDoTexto((m[2] ?? m[3])!, link: link, aoTocar: aoTocar)));
    } else {
      final href = linkSeguro(m[5]!);
      saida.add(href == null
          ? TextSpan(text: m[0])
          // O toque só chega a trecho com texto próprio: o rótulo do link vai como texto, sem marcação dentro.
          : TextSpan(text: m[4], style: link, recognizer: aoTocar?.call(href)));
    }
    ultimo = m.end;
  }
  if (ultimo < texto.length) saida.add(TextSpan(text: texto.substring(ultimo)));
  return saida;
}

class _TextoRico extends StatefulWidget {
  const _TextoRico(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_TextoRico> createState() => _TextoRicoState();
}

class _TextoRicoState extends State<_TextoRico> {
  final _toques = <TapGestureRecognizer>[];

  void _liberar() {
    for (final t in _toques) {
      t.dispose();
    }
    _toques.clear();
  }

  @override
  void dispose() {
    _liberar();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    _liberar();
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final base = TextStyle(color: tema.texto, fontSize: 15, height: 1.5);
    final link = TextStyle(color: tema.primaria, decoration: TextDecoration.underline);
    final abrir = ctx.abrirLink;
    GestureRecognizer? aoTocar(Uri u) {
      if (abrir == null) return null;
      final t = TapGestureRecognizer()..onTap = () => abrir(u);
      _toques.add(t);
      return t;
    }

    Widget rico(String texto, TextStyle estilo) =>
        Text.rich(TextSpan(style: estilo, children: trechosDoTexto(texto, link: link, aoTocar: aoTocar)));

    final titulo = _titulo(ctx, tema);
    final blocos = blocosDoMarkdown(ctx.texto('content') ?? '');
    return SingleChildScrollView(
      padding: const EdgeInsets.all(12),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        if (titulo != null) Padding(padding: const EdgeInsets.only(bottom: 4), child: titulo),
        for (final b in blocos)
          switch (b) {
            Titulo(:final nivel, :final texto) => Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Semantics(
                  header: true,
                  child: rico(texto, base.copyWith(fontSize: const [22.0, 19.0, 16.0][nivel - 1], fontWeight: FontWeight.w700)),
                ),
              ),
            Paragrafo(:final texto) => Padding(padding: const EdgeInsets.only(bottom: 9), child: rico(texto, base)),
            Lista(:final ordenada, :final itens) => Padding(
                padding: const EdgeInsets.only(bottom: 9),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  for (var i = 0; i < itens.length; i++)
                    Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      SizedBox(width: 22, child: Text(ordenada ? '${i + 1}.' : '•', style: base)),
                      Expanded(child: rico(itens[i], base)),
                    ]),
                ]),
              ),
          },
      ]),
    );
  }
}

const textoRico = DefinicaoDeWidget(
  tipo: 'rich-text',
  usaDados: false,
  categoria: 'content',
  construir: _construirTextoRico,
);

Widget _construirTextoRico(BuildContext context, ContextoDoWidget ctx) => _TextoRico(ctx);

// ── date-time ────────────────────────────────────────────────────────────────

var _datasCarregadas = false;

/// A data por extenso e a hora no idioma do app, como o `Intl.DateTimeFormat` do web (`dateStyle: 'full'`).
({String data, String hora}) textoDaDataHora(DateTime agora, String idioma, {bool segundos = false}) {
  if (!_datasCarregadas) {
    initializeDateFormatting();
    _datasCarregadas = true;
  }
  final local = idioma.replaceAll('-', '_');
  final data = DateFormat.yMMMMEEEEd(local).format(agora);
  final hora = (segundos ? DateFormat.Hms(local) : DateFormat.Hm(local)).format(agora);
  return (data: data, hora: hora);
}

class _DataHora extends StatefulWidget {
  const _DataHora(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_DataHora> createState() => _DataHoraState();
}

/// Atualiza a cada segundo ou na virada de cada minuto.
class _DataHoraState extends State<_DataHora> {
  var _agora = clock.now();
  Timer? _timer;

  bool get _segundos => widget.ctx.props['seconds'] == true;

  @override
  void initState() {
    super.initState();
    _agendar();
  }

  @override
  void didUpdateWidget(_DataHora antigo) {
    super.didUpdateWidget(antigo);
    if (antigo.ctx.props['seconds'] != widget.ctx.props['seconds']) _agendar();
  }

  void _agendar() {
    _timer?.cancel();
    final d = clock.now();
    final espera = _segundos ? 1000 - d.millisecond : 60000 - (d.second * 1000 + d.millisecond);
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
    final exibir = widget.ctx.props['display'] is String ? widget.ctx.props['display'] as String : 'datetime';
    final t = textoDaDataHora(_agora, widget.ctx.idioma, segundos: _segundos);
    final grande = exibir == 'date' ? t.data : t.hora;
    final titulo = _titulo(widget.ctx, tema);
    return Padding(
      padding: const EdgeInsets.all(8),
      child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
        ?titulo,
        Flexible(
          child: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(grande,
                key: const ValueKey('date-time-main'),
                textAlign: TextAlign.center,
                style: TextStyle(
                    color: tema.texto,
                    fontSize: 56,
                    fontWeight: FontWeight.w700,
                    height: 1.1,
                    fontFeatures: const [FontFeature.tabularFigures()])),
          ),
        ),
        if (exibir == 'datetime')
          Text(t.data, textAlign: TextAlign.center, style: TextStyle(color: tema.secundario, fontSize: 13)),
      ]),
    );
  }
}

const dataHora = DefinicaoDeWidget(
  tipo: 'date-time',
  usaDados: false,
  categoria: 'content',
  construir: _construirDataHora,
);

Widget _construirDataHora(BuildContext context, ContextoDoWidget ctx) => _DataHora(ctx);

// ── marquee ──────────────────────────────────────────────────────────────────

class _Letreiro extends StatefulWidget {
  const _Letreiro(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Letreiro> createState() => _LetreiroState();
}

/// Texto que cruza da direita para a esquerda, em `speed` pixels por segundo. Com as animações desligadas no aparelho,
/// o texto fica parado, inteiro; em movimento, pode ser pausado (WCAG 2.2.2).
class _LetreiroState extends State<_Letreiro> with SingleTickerProviderStateMixin {
  late final _animacao = AnimationController(vsync: this);
  var _pausado = false;
  double? _distancia;

  @override
  void dispose() {
    _animacao.dispose();
    super.dispose();
  }

  void _ajustar(double distancia, double velocidade) {
    final duracao = Duration(milliseconds: (distancia / velocidade * 1000).round().clamp(1, 1 << 30));
    if (_distancia == distancia && _animacao.duration == duracao) return;
    _distancia = distancia;
    _animacao.duration = duracao;
    // Recomeça com a duração nova depois do quadro: animar durante o build não pode.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !_pausado) _animacao.repeat();
    });
  }

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final texto = ctx.texto('text') ?? '';
    final velocidade = ctx.props['speed'] is num ? (ctx.props['speed'] as num).toDouble().clamp(5, 100000).toDouble() : 60.0;
    final parado = MediaQuery.maybeDisableAnimationsOf(context) ?? false;
    return LayoutBuilder(builder: (context, limites) {
      final tamanho = (limites.maxHeight.isFinite ? limites.maxHeight * 0.45 : 24).clamp(14, 48).toDouble();
      final estilo = TextStyle(color: tema.texto, fontSize: tamanho);
      if (parado) {
        if (_animacao.isAnimating) _animacao.stop();
        _distancia = null;
        return SingleChildScrollView(
          padding: const EdgeInsets.all(8),
          child: Text(texto, key: const ValueKey('marquee-still'), style: estilo),
        );
      }
      final medida = TextPainter(text: TextSpan(text: texto, style: estilo), textDirection: Directionality.of(context), maxLines: 1)
        ..layout();
      final largura = limites.maxWidth;
      final larguraDoTexto = medida.width;
      medida.dispose();
      _ajustar(largura + larguraDoTexto, velocidade);
      return Stack(children: [
        Positioned.fill(
          child: ClipRect(
            child: AnimatedBuilder(
              animation: _animacao,
              builder: (context, filho) => Transform.translate(
                offset: Offset(largura - _animacao.value * (largura + larguraDoTexto), 0),
                child: filho,
              ),
              child: OverflowBox(
                alignment: Alignment.centerLeft,
                maxWidth: double.infinity,
                child: Text(texto, key: const ValueKey('marquee-track'), maxLines: 1, softWrap: false, style: estilo),
              ),
            ),
          ),
        ),
        Positioned(
          right: 4,
          bottom: 4,
          child: IconButton(
            key: const ValueKey('marquee-pause'),
            visualDensity: VisualDensity.compact,
            iconSize: 16,
            color: tema.secundario,
            tooltip: ctx.traducao(_pausado ? 'widget.letreiro.continuar' : 'widget.letreiro.pausar'),
            isSelected: _pausado,
            icon: Icon(_pausado ? Icons.play_arrow : Icons.pause),
            onPressed: () => setState(() {
              _pausado = !_pausado;
              _pausado ? _animacao.stop() : _animacao.repeat();
            }),
          ),
        ),
      ]);
    });
  }
}

const letreiro = DefinicaoDeWidget(
  tipo: 'marquee',
  usaDados: false,
  categoria: 'content',
  construir: _construirLetreiro,
);

Widget _construirLetreiro(BuildContext context, ContextoDoWidget ctx) => _Letreiro(ctx);

// ── image ────────────────────────────────────────────────────────────────────

class _Imagem extends StatefulWidget {
  const _Imagem(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Imagem> createState() => _ImagemState();
}

/// Só arquivos do repositório do tenant, por id, baixados pelo cliente da API com o token e mantidos só em memória.
class _ImagemState extends State<_Imagem> {
  Future<Uint8List>? _bytes;
  String? _id;

  String? get _arquivo => widget.ctx.props['asset'] is String && (widget.ctx.props['asset'] as String).isNotEmpty
      ? widget.ctx.props['asset'] as String
      : null;

  void _carregar() {
    final id = _arquivo;
    if (id == _id && _bytes != null) return;
    _id = id;
    final baixar = widget.ctx.arquivo;
    _bytes = id == null || baixar == null ? null : baixar(id);
  }

  @override
  Widget build(BuildContext context) {
    _carregar();
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final alt = ctx.texto('alt');
    final ajuste = switch (ctx.props['fit']) { 'cover' => BoxFit.cover, 'fill' => BoxFit.fill, _ => BoxFit.contain };
    final titulo = _titulo(ctx, tema);
    Widget aviso(String chave, String estado) => Center(
          key: ValueKey('image-$estado'),
          child: Semantics(
            liveRegion: estado == 'error',
            child: Text(ctx.traducao(chave), textAlign: TextAlign.center, style: TextStyle(color: tema.secundario, fontSize: 13)),
          ),
        );
    final corpo = _bytes == null
        ? aviso('widget.imagem.vazia', 'empty')
        : FutureBuilder<Uint8List>(
            future: _bytes,
            builder: (context, s) {
              if (s.hasError) return aviso('widget.imagem.erro', 'error');
              if (!s.hasData) {
                return const Center(
                    key: ValueKey('image-loading'),
                    child: SizedBox.square(dimension: 24, child: CircularProgressIndicator(strokeWidth: 2)));
              }
              return Image.memory(
                s.data!,
                key: const ValueKey('image-ready'),
                fit: ajuste,
                width: double.infinity,
                height: double.infinity,
                // Sem texto alternativo, a imagem é decorativa.
                semanticLabel: alt,
                excludeFromSemantics: alt == null || alt.isEmpty,
                errorBuilder: (_, _, _) => aviso('widget.imagem.erro', 'error'),
              );
            },
          );
    return Padding(
      padding: EdgeInsets.all(titulo == null ? 0 : 8),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        if (titulo != null) Padding(padding: const EdgeInsets.only(bottom: 4), child: titulo),
        Expanded(child: corpo),
      ]),
    );
  }
}

const imagem = DefinicaoDeWidget(
  tipo: 'image',
  usaDados: false,
  categoria: 'content',
  construir: _construirImagem,
);

Widget _construirImagem(BuildContext context, ContextoDoWidget ctx) => _Imagem(ctx);

/// Os widgets de conteúdo com versão nativa.
const conteudo = [textoRico, dataHora, letreiro, imagem];
