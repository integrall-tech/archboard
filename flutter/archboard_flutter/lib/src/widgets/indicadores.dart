/// Indicadores (tarefa 3.1), com as regras do web: valor agregado, variação sobre a comparação e cor pelo sentido bom.
library;

import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';
import 'formato.dart';

/// Variação do valor sobre a comparação: em % ou, com [pontosPercentuais], em p.p.
num? variacao(num valor, num comparacao, bool pontosPercentuais) {
  if (pontosPercentuais) return valor - comparacao;
  if (comparacao == 0) return null;
  return (valor - comparacao) / comparacao.abs() * 100;
}

/// O texto do cartão de KPI: valor formatado, variação e se ela é boa (nula sem variação).
({String valor, String? variacao, bool? boa}) textoDoKpi(ContextoDoWidget ctx) {
  final p = ctx.props;
  final modo = p['aggregate'] is String ? p['aggregate'] as String : 'sum';
  final campo = ctx.papeis.campo('value');
  final valor = agregar(ctx.dados.rows, campo, modo);
  final comparacao = agregar(ctx.dados.rows, ctx.papeis.campo('compare'), modo);
  final unidade = campo == null ? null : ctx.dados.fields.where((f) => f.field == campo).firstOrNull?.unit;
  final formato = p['format'] is String ? p['format'] as String : null;
  final casas = p['decimals'] is num ? (p['decimals'] as num).toInt() : null;
  final texto = formatarNumero(valor, formato: formato, casas: casas, unidade: unidade, idioma: ctx.idioma);

  final pp = formato == 'percent';
  final delta = valor != null && comparacao != null ? variacao(valor, comparacao, pp) : null;
  if (delta == null) return (valor: texto, variacao: null, boa: null);
  final arredondado = (delta.abs() * 10).round() / 10;
  final quantia = pp
      ? ctx.traducao('widget.kpi.pp', {'n': formatarNumero(arredondado, casas: 1, idioma: ctx.idioma)})
      : formatarNumero(arredondado, formato: 'percent', casas: 1, idioma: ctx.idioma);
  final sobe = delta > 0 && arredondado > 0;
  final desce = delta < 0 && arredondado > 0;
  final seta = sobe ? '▲ ' : (desce ? '▼ ' : '');
  final rotulo = ctx.texto('compareLabel');
  final positivoEBom = p['positiveIsGood'] != false;
  return (
    valor: texto,
    variacao: '$seta$quantia${rotulo == null ? '' : ' $rotulo'}',
    boa: sobe || desce ? sobe == positivoEBom : null,
  );
}

Widget _kpi(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final t = textoDoKpi(ctx);
  final titulo = ctx.texto('title');
  final cor = t.boa == null ? tema.secundario : (t.boa! ? tema.positivo : tema.negativo);
  return Padding(
    padding: const EdgeInsets.all(12),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        if (titulo != null)
          Text(titulo, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.secundario, fontSize: 13)),
        Flexible(
          child: FittedBox(
            fit: BoxFit.scaleDown,
            alignment: Alignment.centerLeft,
            child: Text(t.valor,
                style: TextStyle(
                    color: tema.texto, fontSize: 32, fontWeight: FontWeight.w700, fontFeatures: const [FontFeature.tabularFigures()])),
          ),
        ),
        if (t.variacao != null)
          Text(t.variacao!, style: TextStyle(color: cor, fontSize: 13, fontWeight: FontWeight.w500)),
      ],
    ),
  );
}

const cartaoDeKpi = DefinicaoDeWidget(
  tipo: 'kpi-card',
  papeis: [Papel('value', obrigatorio: true), Papel('compare')],
  construir: _kpi,
);

String? _formato(ContextoDoWidget ctx) => ctx.props['format'] is String ? ctx.props['format'] as String : null;
int? _casas(ContextoDoWidget ctx) => ctx.props['decimals'] is num ? (ctx.props['decimals'] as num).toInt() : null;
String _modo(ContextoDoWidget ctx) => ctx.props['aggregate'] is String ? ctx.props['aggregate'] as String : 'sum';
String? _unidade(ContextoDoWidget ctx, String? campo) =>
    campo == null ? null : ctx.dados.fields.where((f) => f.field == campo).firstOrNull?.unit;

Widget? _titulo(ContextoDoWidget ctx, TemaDoPainel tema) {
  final t = ctx.texto('title');
  return t == null
      ? null
      : Text(
          t,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(color: tema.secundario, fontSize: 13),
        );
}

// ── counter ──────────────────────────────────────────────────────────────────

/// O valor do contador: agregado do papel `value`, e o texto final formatado.
({num? valor, String texto}) textoDoContador(ContextoDoWidget ctx) {
  final campo = ctx.papeis.campo('value');
  final valor = agregar(ctx.dados.rows, campo, _modo(ctx));
  return (
    valor: valor,
    texto: formatarNumero(
      valor,
      formato: _formato(ctx) ?? 'integer',
      casas: _casas(ctx),
      unidade: _unidade(ctx, campo),
      idioma: ctx.idioma,
    ),
  );
}

class _Contador extends StatefulWidget {
  const _Contador(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Contador> createState() => _ContadorState();
}

/// Anima do valor anterior ao novo, como no web; o primeiro valor aparece sem animação, e nada anima com as animações
/// desligadas no aparelho. O leitor de tela recebe só o valor final.
class _ContadorState extends State<_Contador> {
  num? _anterior;

  @override
  void didUpdateWidget(_Contador antigo) {
    super.didUpdateWidget(antigo);
    _anterior = textoDoContador(antigo.ctx).valor;
  }

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final alvo = textoDoContador(ctx);
    final ms = ctx.props['durationMs'] is num ? (ctx.props['durationMs'] as num).toInt() : 600;
    final parado = MediaQuery.maybeDisableAnimationsOf(context) ?? false;
    final de = _anterior;
    final anima = !parado && ms > 0 && de != null && alvo.valor != null && de != alvo.valor;
    final campo = ctx.papeis.campo('value');
    String formatar(num? v) => formatarNumero(
      v,
      formato: _formato(ctx) ?? 'integer',
      casas: _casas(ctx),
      unidade: _unidade(ctx, campo),
      idioma: ctx.idioma,
    );
    final titulo = _titulo(ctx, tema);
    return Semantics(
      label: alvo.texto,
      excludeSemantics: true,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            ?titulo,
            Flexible(
              child: FittedBox(
                fit: BoxFit.scaleDown,
                alignment: Alignment.centerLeft,
                child: TweenAnimationBuilder<double>(
                  key: ValueKey(alvo.valor),
                  tween: Tween(begin: (anima ? de : alvo.valor ?? 0).toDouble(), end: (alvo.valor ?? 0).toDouble()),
                  duration: Duration(milliseconds: anima ? ms : 0),
                  curve: Curves.easeOutCubic,
                  builder: (_, v, _) => Text(
                    alvo.valor == null ? alvo.texto : formatar(v),
                    style: TextStyle(
                      color: tema.texto,
                      fontSize: 32,
                      fontWeight: FontWeight.w700,
                      fontFeatures: const [FontFeature.tabularFigures()],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

const contador = DefinicaoDeWidget(
  tipo: 'counter',
  papeis: [Papel('value', obrigatorio: true)],
  aceitaTempoReal: true,
  construir: _construirContador,
);

Widget _construirContador(BuildContext context, ContextoDoWidget ctx) => _Contador(ctx);

// ── gauge e ring-progress ────────────────────────────────────────────────────

/// O percentual de `value` sobre `target` ou, sem meta, sobre `max` (padrão 100), e os textos, como no web.
({num? percentual, String textoDoPercentual, String? textoDaMeta}) leituraDoProgresso(ContextoDoWidget ctx) {
  final modo = _modo(ctx);
  final campoValor = ctx.papeis.campo('value');
  final campoMeta = ctx.papeis.campo('target');
  final valor = agregar(ctx.dados.rows, campoValor, modo);
  final meta = agregar(ctx.dados.rows, campoMeta, modo);
  final maximo = meta ?? (ctx.props['max'] is num ? ctx.props['max'] as num : 100);
  final percentual = valor != null && maximo != 0 ? valor / maximo * 100 : null;
  final textoDaMeta = meta == null
      ? null
      : ctx.traducao('widget.meta.da-meta', {
          'target': formatarNumero(
            meta,
            formato: _formato(ctx),
            casas: _casas(ctx),
            unidade: _unidade(ctx, campoMeta),
            idioma: ctx.idioma,
          ),
        });
  return (
    percentual: percentual,
    textoDoPercentual: formatarNumero(percentual, formato: 'percent', idioma: ctx.idioma),
    textoDaMeta: textoDaMeta,
  );
}

double _fracao(num? p) => ((p ?? 0).clamp(0, 100)) / 100;

class _Arco extends CustomPainter {
  _Arco({required this.fracao, required this.cheio, required this.vazio, required this.meio});

  final double fracao;
  final Color cheio, vazio;

  /// Meio círculo (medidor) ou círculo inteiro (anel).
  final bool meio;

  @override
  void paint(Canvas canvas, Size size) {
    final espessura = math.max(meio ? 8.0 : 6.0, size.width * (meio ? 0.09 : 0.1));
    final raio = (meio ? size.width / 2 : size.shortestSide / 2) - espessura / 2;
    final centro = meio ? Offset(size.width / 2, size.height) : size.center(Offset.zero);
    final rect = Rect.fromCircle(center: centro, radius: raio);
    final inicio = meio ? math.pi : -math.pi / 2;
    final total = meio ? math.pi : 2 * math.pi;
    Paint traco(Color c) => Paint()
      ..color = c
      ..style = PaintingStyle.stroke
      ..strokeWidth = espessura
      ..strokeCap = meio ? StrokeCap.butt : StrokeCap.round;
    canvas.drawArc(rect, inicio, total, false, traco(vazio));
    if (fracao > 0) canvas.drawArc(rect, inicio, total * fracao, false, traco(cheio));
  }

  @override
  bool shouldRepaint(_Arco o) => o.fracao != fracao || o.cheio != cheio || o.vazio != vazio || o.meio != meio;
}

Widget _progresso(BuildContext context, ContextoDoWidget ctx, {required bool meio}) {
  final tema = TemaDoPainelEscopo.of(context);
  final l = leituraDoProgresso(ctx);
  final titulo = _titulo(ctx, tema);
  final cor = tema.paleta.isNotEmpty ? tema.paleta.first : tema.primaria;
  final percentual = Text(
    l.textoDoPercentual,
    style: TextStyle(
      color: tema.texto,
      fontSize: 24,
      fontWeight: FontWeight.w700,
      fontFeatures: const [FontFeature.tabularFigures()],
    ),
  );
  return Padding(
    padding: const EdgeInsets.all(12),
    child: Column(
      children: [
        ?titulo,
        Expanded(
          child: LayoutBuilder(
            builder: (context, c) {
              // No medidor, o arco mede metade da largura de altura, e a linha do percentual vem embaixo.
              const linha = 32.0;
              final lado = meio
                  ? math.max(0.0, math.min(c.maxWidth, (c.maxHeight - linha - 4) * 2))
                  : math.min(c.maxWidth, c.maxHeight);
              final arco = CustomPaint(
                size: meio ? Size(lado, lado / 2) : Size.square(lado),
                painter: _Arco(fracao: _fracao(l.percentual), cheio: cor, vazio: tema.borda, meio: meio),
              );
              return Center(
                child: ExcludeSemantics(
                  child: meio
                      ? Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            arco,
                            const SizedBox(height: 4),
                            SizedBox(
                              height: linha,
                              child: FittedBox(child: percentual),
                            ),
                          ],
                        )
                      : Stack(
                          alignment: Alignment.center,
                          children: [
                            arco,
                            SizedBox(
                              width: lado * 0.6,
                              child: FittedBox(child: percentual),
                            ),
                          ],
                        ),
                ),
              );
            },
          ),
        ),
        Semantics(
          label: [l.textoDoPercentual, ?l.textoDaMeta].join(', '),
          excludeSemantics: true,
          child: l.textoDaMeta == null
              ? const SizedBox.shrink()
              : Text(l.textoDaMeta!, style: TextStyle(color: tema.secundario, fontSize: 13)),
        ),
      ],
    ),
  );
}

const _papeisDoProgresso = [Papel('value', obrigatorio: true), Papel('target')];

const medidor = DefinicaoDeWidget(tipo: 'gauge', papeis: _papeisDoProgresso, construir: _construirMedidor);
const anelDeProgresso = DefinicaoDeWidget(tipo: 'ring-progress', papeis: _papeisDoProgresso, construir: _construirAnel);

Widget _construirMedidor(BuildContext context, ContextoDoWidget ctx) => _progresso(context, ctx, meio: true);
Widget _construirAnel(BuildContext context, ContextoDoWidget ctx) => _progresso(context, ctx, meio: false);

// ── goal-bar ─────────────────────────────────────────────────────────────────

/// Os percentuais de `value` e de `expected` sobre `target`, e os textos, como no web. Sem `value`, ou com meta que não é
/// maior que zero, não há percentual.
({num? percentual, num? esperado, String textoDoPercentual, String? textoDoEsperado, String? textoDaMeta})
leituraDaBarraDeMeta(ContextoDoWidget ctx) {
  final modo = _modo(ctx);
  final campoMeta = ctx.papeis.campo('target');
  final meta = agregar(ctx.dados.rows, campoMeta, modo);
  num? sobreAMeta(String papel) {
    final v = agregar(ctx.dados.rows, ctx.papeis.campo(papel), modo);
    return v != null && meta != null && meta > 0 ? v * 100 / meta : null;
  }

  String texto(num? p) => formatarNumero(p, formato: 'percent', idioma: ctx.idioma);
  final percentual = sobreAMeta('value');
  final esperado = sobreAMeta('expected');
  return (
    percentual: percentual,
    esperado: esperado,
    textoDoPercentual: texto(percentual),
    textoDoEsperado: esperado == null ? null : ctx.traducao('widget.meta.esperado', {'percent': texto(esperado)}),
    textoDaMeta: meta == null
        ? null
        : ctx.traducao('widget.meta.da-meta', {
            'target': formatarNumero(
              meta,
              formato: _formato(ctx),
              casas: _casas(ctx),
              unidade: _unidade(ctx, campoMeta),
              idioma: ctx.idioma,
            ),
          }),
  );
}

class _Barra extends CustomPainter {
  _Barra({required this.fracao, required this.esperado, required this.cheio, required this.vazio, required this.marca});

  final double fracao;
  final double? esperado;
  final Color cheio, vazio, marca;

  /// Quanto a marca do esperado passa da barra, em cima e embaixo.
  static const sobra = 5.0;

  @override
  void paint(Canvas canvas, Size size) {
    final trilho = RRect.fromLTRBR(
      0,
      sobra,
      size.width,
      size.height - sobra,
      Radius.circular((size.height - 2 * sobra) / 2),
    );
    canvas.drawRRect(trilho, Paint()..color = vazio);
    if (fracao > 0) {
      canvas
        ..save()
        ..clipRRect(trilho)
        ..drawRRect(
          RRect.fromLTRBR(0, trilho.top, size.width * fracao, trilho.bottom, trilho.tlRadius),
          Paint()..color = cheio,
        )
        ..restore();
    }
    final e = esperado;
    if (e != null) canvas.drawRect(Rect.fromLTWH(size.width * e - 1.5, 0, 3, size.height), Paint()..color = marca);
  }

  @override
  bool shouldRepaint(_Barra o) =>
      o.fracao != fracao || o.esperado != esperado || o.cheio != cheio || o.vazio != vazio || o.marca != marca;
}

Widget _construirBarraDeMeta(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final l = leituraDaBarraDeMeta(ctx);
  final titulo = _titulo(ctx, tema);
  final menor = TextStyle(color: tema.secundario, fontSize: 13, fontFeatures: const [FontFeature.tabularFigures()]);
  return Padding(
    padding: const EdgeInsets.all(12),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ?titulo,
        Expanded(
          child: Semantics(
            label: [l.textoDoPercentual, ?l.textoDaMeta, ?l.textoDoEsperado].join(', '),
            excludeSemantics: true,
            child: LayoutBuilder(
              builder: (context, c) {
                final barra = (c.maxHeight * 0.14).clamp(10.0, 28.0);
                return Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Flexible(
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          Expanded(
                            child: FittedBox(
                              fit: BoxFit.scaleDown,
                              alignment: Alignment.bottomLeft,
                              child: Text(
                                l.textoDoPercentual,
                                style: TextStyle(
                                  color: tema.texto,
                                  fontSize: 32,
                                  fontWeight: FontWeight.w700,
                                  fontFeatures: const [FontFeature.tabularFigures()],
                                ),
                              ),
                            ),
                          ),
                          if (l.textoDoEsperado != null)
                            Expanded(
                              child: Text(
                                l.textoDoEsperado!,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                textAlign: TextAlign.end,
                                style: menor,
                              ),
                            ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 4),
                    CustomPaint(
                      size: Size(c.maxWidth, barra + 2 * _Barra.sobra),
                      painter: _Barra(
                        fracao: _fracao(l.percentual),
                        esperado: l.esperado == null ? null : _fracao(l.esperado),
                        cheio: tema.paleta.isNotEmpty ? tema.paleta.first : tema.primaria,
                        vazio: tema.borda,
                        marca: tema.texto,
                      ),
                    ),
                    const SizedBox(height: 4),
                    if (l.textoDaMeta != null)
                      Text(l.textoDaMeta!, maxLines: 1, overflow: TextOverflow.ellipsis, style: menor),
                  ],
                );
              },
            ),
          ),
        ),
      ],
    ),
  );
}

const barraDeMeta = DefinicaoDeWidget(
  tipo: 'goal-bar',
  papeis: [Papel('value', obrigatorio: true), Papel('target', obrigatorio: true), Papel('expected')],
  construir: _construirBarraDeMeta,
);
