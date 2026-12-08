/// Gráficos (tarefa 3.2), com as regras do web (`web/archboard-react/src/widgets/graficos/opcoes.ts`): a mesma
/// tabulação, a mesma legenda automática, os mesmos formatos de valor e de eixo e o mesmo resumo para leitor de tela.
/// O desenho é do `fl_chart`; o funil é desenho próprio.
library;

import 'dart:math' as math;

import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';
import 'formato.dart';

// ── parte pura ───────────────────────────────────────────────────────────────

class SerieDoGrafico {
  const SerieDoGrafico(this.nome, this.valores);
  final String nome;
  final List<num?> valores;
}

class TabelaDoGrafico {
  const TabelaDoGrafico(this.categorias, this.series);
  final List<String> categorias;
  final List<SerieDoGrafico> series;
}

String _rotulo(Object? v) => v == null ? '' : '$v';

/// Categorias na ordem das linhas; uma série por campo de valor ou, com [campoDaSerie], uma por valor da dimensão.
/// Linhas repetidas na mesma categoria somam.
TabelaDoGrafico tabular(List<Map<String, dynamic>> linhas, String? categoria, List<String> valores,
    [String? campoDaSerie]) {
  final categorias = <String>[];
  final indice = <String, int>{};
  for (final r in linhas) {
    final c = _rotulo(categoria == null ? '' : r[categoria]);
    if (!indice.containsKey(c)) {
      indice[c] = categorias.length;
      categorias.add(c);
    }
  }
  List<num?> vazia() => List<num?>.filled(categorias.length, null);
  void somar(List<num?> alvo, Map<String, dynamic> r, String campo) {
    final n = paraNumero(r[campo]);
    if (n == null) return;
    final i = indice[_rotulo(categoria == null ? '' : r[categoria])]!;
    alvo[i] = (alvo[i] ?? 0) + n;
  }

  if (campoDaSerie != null && valores.isNotEmpty) {
    final porNome = <String, List<num?>>{};
    for (final r in linhas) {
      somar(porNome.putIfAbsent(_rotulo(r[campoDaSerie]), vazia), r, valores.first);
    }
    return TabelaDoGrafico(categorias, [for (final e in porNome.entries) SerieDoGrafico(e.key, e.value)]);
  }
  return TabelaDoGrafico(categorias, [
    for (final f in valores)
      SerieDoGrafico(f, () {
        final v = vazia();
        for (final r in linhas) {
          somar(v, r, f);
        }
        return v;
      }()),
  ]);
}

/// Legenda: `true` e `false` mandam; `auto` (o padrão) mostra com mais de um item.
bool mostrarLegenda(Object? legenda, int itens) {
  if (legenda == true || legenda == 'true') return true;
  if (legenda == false || legenda == 'false') return false;
  return itens > 1;
}

/// Cada série em percentual do total da categoria (empilhado 100%).
List<SerieDoGrafico> emPercentual(TabelaDoGrafico t) {
  final totais = [
    for (var i = 0; i < t.categorias.length; i++) t.series.fold<num>(0, (s, x) => s + (x.valores[i] ?? 0)),
  ];
  return [
    for (final s in t.series)
      SerieDoGrafico(s.nome, [
        for (var i = 0; i < s.valores.length; i++)
          s.valores[i] == null || totais[i] == 0 ? null : s.valores[i]! / totais[i] * 100,
      ]),
  ];
}

/// Os formatos do gráfico: o valor, como no widget; o eixo, compacto (percentual sem casas).
class FormatosDoGrafico {
  FormatosDoGrafico(ContextoDoWidget ctx, String? unidade, {bool percentual = false})
      : _ctx = ctx,
        _unidade = unidade,
        _percentual = percentual;

  final ContextoDoWidget _ctx;
  final String? _unidade;
  final bool _percentual;

  String? get _formato => _ctx.props['format'] is String ? _ctx.props['format'] as String : null;
  int? get _casas => _ctx.props['decimals'] is num ? (_ctx.props['decimals'] as num).toInt() : null;

  String valor(num? v) => _percentual
      ? formatarNumero(v, formato: 'percent', casas: 1, idioma: _ctx.idioma)
      : formatarNumero(v, formato: _formato, casas: _casas, unidade: _unidade, idioma: _ctx.idioma);

  String eixo(num? v) => _percentual || _formato == 'percent'
      ? formatarNumero(v, formato: 'percent', casas: 0, idioma: _ctx.idioma)
      : formatarNumero(v, formato: 'compact', unidade: _formato == 'currency' ? _unidade : null, idioma: _ctx.idioma);
}

String? _unidadeDe(ContextoDoWidget ctx, String? campo) =>
    campo == null ? null : ctx.dados.fields.where((f) => f.field == campo).firstOrNull?.unit;

/// O resumo para leitor de tela: título (ou o nome do tipo), quantos itens, o maior e o menor.
String resumoDoGrafico(ContextoDoWidget ctx, String tipo, List<num> valores, FormatosDoGrafico f, int itens) {
  final titulo = ctx.texto('title') ?? ctx.traducao('widget.tipo.$tipo');
  return ctx.traducao('widget.grafico.resumo', {
    'title': titulo,
    'n': itens,
    'max': f.valor(valores.isEmpty ? null : valores.reduce(math.max)),
    'min': f.valor(valores.isEmpty ? null : valores.reduce(math.min)),
  });
}

List<num> _numeros(Iterable<SerieDoGrafico> series) => [
      for (final s in series)
        for (final v in s.valores) ?v,
    ];

/// Toque solto (e não arrasto): é o que vira `select`.
bool _toque(FlTouchEvent e) => e is FlTapUpEvent;

/// O `select` de uma categoria, pelo índice; fora da faixa, nada.
void _selecionar(ContextoDoWidget ctx, List<String> nomes, int? i) {
  if (i != null && i >= 0 && i < nomes.length) ctx.emitir('select', nomes[i]);
}

// ── desenho ──────────────────────────────────────────────────────────────────

Color _cor(TemaDoPainel tema, int i) =>
    tema.paleta.isEmpty ? tema.primaria : tema.paleta[i % tema.paleta.length];

TextStyle _estiloDoEixo(TemaDoPainel tema) => TextStyle(color: tema.secundario, fontSize: 11);

FlGridData _grade(TemaDoPainel tema, [double? intervalo]) => FlGridData(
      drawVerticalLine: false,
      horizontalInterval: intervalo,
      getDrawingHorizontalLine: (_) => FlLine(color: tema.borda, strokeWidth: 1),
    );

/// A faixa do eixo de valores: do menor ao maior número (com o zero, nos gráficos que partem dele).
({double min, double max}) faixaDoEixo(Iterable<num> valores, {bool comZero = true}) {
  var min = comZero ? 0.0 : double.infinity, max = comZero ? 0.0 : -double.infinity;
  for (final v in valores) {
    min = math.min(min, v.toDouble());
    max = math.max(max, v.toDouble());
  }
  return min.isFinite ? (min: min, max: max) : (min: 0, max: 0);
}

/// Intervalo "redondo" (1, 2, 2,5 ou 5 vezes uma potência de 10) para cerca de cinco divisões, como o ECharts do web.
/// Sem ele, o `fl_chart` põe uma marca a cada ~30 px, e o eixo de um gráfico alto fica cheio de rótulos.
double? intervaloDoEixo(({double min, double max}) faixa) {
  final bruto = (faixa.max - faixa.min) / 5;
  if (bruto <= 0 || !bruto.isFinite) return null;
  final potencia = math.pow(10, (math.log(bruto) / math.ln10).floor()).toDouble();
  for (final m in const [1, 2, 2.5, 5, 10]) {
    if (bruto <= m * potencia) return m * potencia;
  }
  return 10 * potencia;
}

/// Largura para o maior rótulo do eixo de valores, numa linha só.
double _larguraDoEixo(FormatosDoGrafico f, ({double min, double max}) faixa) {
  final maior = math.max(f.eixo(faixa.min).length, f.eixo(faixa.max).length);
  return (maior * 6.2 + 10).clamp(32, 88).toDouble();
}

/// Os rótulos dos eixos: valores à esquerda (compactos) e categorias embaixo, pulando para caber na largura.
///
/// [deitado]: o gráfico girado um quarto de volta (barras deitadas, `rotationQuarterTurns: 1`), em que o lado de baixo
/// vira o esquerdo e o direito vira o de baixo. Como no web, as categorias ficam à esquerda, com o nome inteiro, e os
/// valores embaixo; [largura] é então a altura do gráfico, pela qual as categorias se espaçam.
FlTitlesData _titulos(TemaDoPainel tema, List<String> categorias, FormatosDoGrafico f, double largura,
    {FormatosDoGrafico? direita, bool categoriasEmX = true, ({double min, double max})? faixa,
    ({double min, double max})? faixaDireita, bool deitado = false, double larguraDasCategorias = 0}) {
  final passo = math.max(1, (categorias.length * (deitado ? 18 : 56) / math.max(1, largura)).ceil());
  Widget categoria(double v, TitleMeta meta) {
    final i = v.round();
    if ((v - i).abs() > 0.01 || i < 0 || i >= categorias.length || i % passo != 0) return const SizedBox.shrink();
    return SideTitleWidget(
      meta: meta,
      child: Text(categorias[i], maxLines: 1, overflow: TextOverflow.ellipsis, style: _estiloDoEixo(tema)),
    );
  }

  AxisTitles valores(FormatosDoGrafico fmt, ({double min, double max})? fx) => AxisTitles(
        sideTitles: SideTitles(
          showTitles: true,
          reservedSize: deitado ? 22 : (fx == null ? 44 : _larguraDoEixo(fmt, fx)),
          interval: fx == null ? null : intervaloDoEixo(fx),
          getTitlesWidget: (v, meta) => v == meta.max || v == meta.min && v != 0
              ? const SizedBox.shrink()
              : SideTitleWidget(
                  meta: meta,
                  child: Text(fmt.eixo(v), maxLines: 1, softWrap: false, style: _estiloDoEixo(tema)),
                ),
        ),
      );
  final eixoDasCategorias = AxisTitles(
    sideTitles: SideTitles(
        showTitles: true, reservedSize: deitado ? larguraDasCategorias : 24, interval: 1, getTitlesWidget: categoria),
  );
  const nada = AxisTitles();
  if (deitado) {
    return FlTitlesData(topTitles: nada, leftTitles: nada, rightTitles: valores(f, faixa), bottomTitles: eixoDasCategorias);
  }
  return FlTitlesData(
    topTitles: nada,
    rightTitles: direita == null ? nada : valores(direita, faixaDireita),
    leftTitles: categoriasEmX ? valores(f, faixa) : eixoDasCategorias,
    bottomTitles: categoriasEmX ? eixoDasCategorias : valores(f, faixa),
  );
}

Widget _legenda(TemaDoPainel tema, List<String> nomes) => Padding(
      padding: const EdgeInsets.only(top: 6),
      child: Wrap(
        alignment: WrapAlignment.center,
        spacing: 12,
        runSpacing: 4,
        children: [
          for (var i = 0; i < nomes.length; i++)
            Row(mainAxisSize: MainAxisSize.min, children: [
              Container(width: 10, height: 10, decoration: BoxDecoration(color: _cor(tema, i), shape: BoxShape.circle)),
              const SizedBox(width: 4),
              Text(nomes[i], style: TextStyle(color: tema.secundario, fontSize: 12)),
            ]),
        ],
      ),
    );

/// O que cada tipo desenha: o gráfico, os nomes da legenda (vazio sem legenda) e os números do resumo.
typedef _Desenho = ({Widget grafico, List<String> legenda, List<num> valores, int itens, FormatosDoGrafico formatos});

_Desenho _cartesiano(ContextoDoWidget ctx, TemaDoPainel tema, String tipo, double largura, double altura) {
  final cat = ctx.papeis.campo('category');
  final campos = ctx.papeis.campos['value'] ?? const <String>[];
  final t = tabular(ctx.dados.rows, cat, campos, ctx.papeis.campo('series'));
  final empilhado = tipo == 'stacked';
  final percentual = empilhado && ctx.props['percent'] == true;
  final series = percentual ? emPercentual(t) : t.series;
  final f = FormatosDoGrafico(ctx, _unidadeDe(ctx, campos.firstOrNull), percentual: percentual);
  final campoDaMeta = tipo == 'bar' ? ctx.papeis.campo('target') : null;
  final meta = campoDaMeta == null ? null : tabular(ctx.dados.rows, cat, [campoDaMeta]).series.first.valores;
  final legenda = mostrarLegenda(ctx.props['legend'], series.length + (meta == null ? 0 : 1));
  final nomes = legenda ? [...series.map((s) => s.nome), if (meta != null) ctx.traducao('widget.papel.target')] : <String>[];
  final rotulos = ctx.props['labels'] == true || (meta != null && ctx.props['labels'] != false);
  final n = t.categorias.length;
  final linhaOuArea = tipo == 'line' || tipo == 'area';
  final faixa = percentual
      ? (min: 0.0, max: 100.0)
      : faixaDoEixo([
          if (empilhado)
            for (var j = 0; j < n; j++) series.fold<num>(0, (soma, s) => soma + (s.valores[j] ?? 0))
          else
            ..._numeros(series),
          ...?meta?.whereType<num>(),
        ]);
  final intervalo = intervaloDoEixo(faixa);
  final deitado = tipo == 'bar';
  // Barras deitadas: o nome inteiro da categoria à esquerda, como no web, até 40% da largura.
  final larguraDasCategorias = deitado
      ? math.min(largura * 0.4, t.categorias.fold<int>(0, (m, c) => math.max(m, c.length)) * 6.5 + 10)
      : 0.0;
  final titulos = _titulos(tema, t.categorias, f, deitado ? altura : largura,
      faixa: faixa, deitado: deitado, larguraDasCategorias: larguraDasCategorias);

  if (linhaOuArea) {
    final grafico = LineChart(LineChartData(
      minX: n <= 1 ? -0.5 : 0,
      // Como no web (ECharts), o eixo de valores parte do zero.
      minY: faixa.min,
      maxX: n <= 1 ? 0.5 : (n - 1).toDouble(),
      gridData: _grade(tema, intervalo),
      borderData: FlBorderData(show: false),
      titlesData: titulos,
      lineTouchData: LineTouchData(
        touchCallback: (e, r) {
          if (_toque(e)) _selecionar(ctx, t.categorias, r?.lineBarSpots?.firstOrNull?.x.round());
        },
        touchTooltipData: LineTouchTooltipData(
          getTooltipItems: (spots) => [
            for (final s in spots)
              LineTooltipItem(f.valor(s.y), TextStyle(color: _cor(tema, s.barIndex), fontSize: 12)),
          ],
        ),
      ),
      lineBarsData: [
        for (var i = 0; i < series.length; i++)
          LineChartBarData(
            spots: [
              for (var j = 0; j < n; j++)
                series[i].valores[j] == null ? FlSpot.nullSpot : FlSpot(j.toDouble(), series[i].valores[j]!.toDouble()),
            ],
            isCurved: ctx.props['smooth'] == true,
            preventCurveOverShooting: true,
            color: _cor(tema, i),
            barWidth: 2,
            dotData: FlDotData(show: n <= 31),
            belowBarData: BarAreaData(show: tipo == 'area', color: _cor(tema, i).withValues(alpha: 0.15)),
          ),
      ],
    ));
    return (grafico: grafico, legenda: nomes, valores: _numeros(t.series), itens: n, formatos: f);
  }

  // Colunas, barras (deitadas), agrupadas e empilhadas. A espessura sai do espaço de cada categoria: a largura, nas
  // colunas; a altura, nas barras deitadas.
  final porGrupo = empilhado ? 1 : series.length;
  final espaco = deitado ? altura : largura;
  final larguraDaBarra = math.min(48.0, math.max(4.0, espaco / math.max(1, n) / (porGrupo + 1)));
  final grupos = <BarChartGroupData>[];
  for (var j = 0; j < n; j++) {
    final hastes = <BarChartRodData>[];
    if (empilhado) {
      var base = 0.0;
      final pilha = <BarChartRodStackItem>[];
      for (var i = 0; i < series.length; i++) {
        final v = (series[i].valores[j] ?? 0).toDouble();
        pilha.add(BarChartRodStackItem(base, base + v, _cor(tema, i)));
        base += v;
      }
      hastes.add(BarChartRodData(
          toY: base, width: larguraDaBarra, rodStackItems: pilha, borderRadius: BorderRadius.zero, color: _cor(tema, 0)));
    } else {
      for (var i = 0; i < series.length; i++) {
        final alvo = meta?[j];
        hastes.add(BarChartRodData(
          toY: (series[i].valores[j] ?? 0).toDouble(),
          width: larguraDaBarra,
          color: _cor(tema, i),
          borderRadius: BorderRadius.zero,
          // A meta (só em `bar`): o trilho claro até a meta, atrás da barra.
          backDrawRodData: alvo == null
              ? null
              : BackgroundBarChartRodData(show: true, toY: alvo.toDouble(), color: tema.borda),
        ));
      }
    }
    grupos.add(BarChartGroupData(
      x: j,
      barRods: hastes,
      barsSpace: 2,
      showingTooltipIndicators: rotulos ? [for (var k = 0; k < hastes.length; k++) k] : const [],
    ));
  }
  String rotuloDaHaste(int grupo, int haste, double y) {
    final alvo = meta?[grupo];
    if (meta != null) return alvo == null || alvo == 0 ? '' : formatarNumero(y / alvo * 100, formato: 'percent', casas: 0, idioma: ctx.idioma);
    return f.valor(y);
  }

  final grafico = BarChart(BarChartData(
    alignment: BarChartAlignment.spaceAround,
    rotationQuarterTurns: deitado ? 1 : 0,
    maxY: percentual ? 100 : null,
    barGroups: grupos,
    gridData: _grade(tema, intervalo),
    borderData: FlBorderData(show: false),
    titlesData: titulos,
    barTouchData: BarTouchData(
      // Com rótulos, o balão é o rótulo fixo: o toque não mexe nele, mas ainda filtra.
      handleBuiltInTouches: !rotulos,
      touchCallback: (e, r) {
        if (_toque(e)) _selecionar(ctx, t.categorias, r?.spot?.touchedBarGroupIndex);
      },
      touchTooltipData: BarTouchTooltipData(
        getTooltipColor: (_) => rotulos ? Colors.transparent : tema.superficie,
        tooltipPadding: rotulos ? EdgeInsets.zero : const EdgeInsets.all(6),
        tooltipMargin: rotulos ? 2 : 8,
        getTooltipItem: (g, gi, rod, ri) => BarTooltipItem(
          rotuloDaHaste(g.x, ri, rod.toY),
          TextStyle(color: rotulos ? tema.secundario : tema.texto, fontSize: 11, fontWeight: FontWeight.w500),
        ),
      ),
    ),
  ));
  return (grafico: grafico, legenda: nomes, valores: _numeros(t.series), itens: n, formatos: f);
}

_Desenho _combinado(ContextoDoWidget ctx, TemaDoPainel tema, double largura) {
  final cat = ctx.papeis.campo('category');
  final barras = ctx.papeis.campos['value'] ?? const <String>[];
  final linhas = ctx.papeis.campos['line'] ?? const <String>[];
  final t = tabular(ctx.dados.rows, cat, [...barras, ...linhas]);
  final f = FormatosDoGrafico(ctx, _unidadeDe(ctx, barras.firstOrNull ?? linhas.firstOrNull));
  final fl = FormatosDoGrafico(ctx, _unidadeDe(ctx, linhas.firstOrNull));
  final segundo = ctx.props['secondaryAxis'] == true && linhas.isNotEmpty;
  final n = t.categorias.length;
  final todas = _numeros(t.series);
  double teto(Iterable<SerieDoGrafico> s) {
    final v = _numeros(s);
    return v.isEmpty ? 1 : math.max(0, v.reduce(math.max)).toDouble() * 1.1;
  }

  final sb = t.series.take(barras.length).toList();
  final sl = t.series.skip(barras.length).toList();
  final maxBarras = segundo ? teto(sb) : teto(t.series);
  final maxLinhas = segundo ? teto(sl) : maxBarras;
  final titulos = _titulos(tema, t.categorias, f, largura,
      direita: segundo ? fl : null, faixa: (min: 0, max: maxBarras), faixaDireita: (min: 0, max: maxLinhas));
  final semRotulos = titulos.copyWith(
    leftTitles: AxisTitles(sideTitles: SideTitles(showTitles: true, reservedSize: 44, getTitlesWidget: (_, _) => const SizedBox.shrink())),
    bottomTitles: AxisTitles(sideTitles: SideTitles(showTitles: true, reservedSize: 24, getTitlesWidget: (_, _) => const SizedBox.shrink())),
    rightTitles: segundo ? titulos.rightTitles : const AxisTitles(),
  );
  final larguraDaBarra = math.min(48.0, math.max(4.0, largura / math.max(1, n) / (sb.length + 1)));
  // As linhas passam pelo centro de cada grupo de barras: x de -0,5 a n-0,5, como o `spaceAround` das barras.
  final grafico = Stack(children: [
    BarChart(BarChartData(
      alignment: BarChartAlignment.spaceAround,
      minY: 0,
      maxY: maxBarras,
      gridData: _grade(tema, intervaloDoEixo((min: 0, max: maxBarras))),
      borderData: FlBorderData(show: false),
      titlesData: segundo ? titulos.copyWith(rightTitles: semRotulos.leftTitles) : titulos,
      barTouchData: BarTouchData(enabled: false),
      barGroups: [
        for (var j = 0; j < n; j++)
          BarChartGroupData(x: j, barsSpace: 2, barRods: [
            for (var i = 0; i < sb.length; i++)
              BarChartRodData(
                  toY: (sb[i].valores[j] ?? 0).toDouble(),
                  width: larguraDaBarra,
                  color: _cor(tema, i),
                  borderRadius: BorderRadius.zero),
          ]),
      ],
    )),
    LineChart(LineChartData(
      minX: -0.5,
      maxX: n - 0.5,
      minY: 0,
      maxY: maxLinhas,
      gridData: const FlGridData(show: false),
      borderData: FlBorderData(show: false),
      titlesData: semRotulos,
      lineTouchData: LineTouchData(
        touchCallback: (e, r) {
          if (_toque(e)) _selecionar(ctx, t.categorias, r?.lineBarSpots?.firstOrNull?.x.round());
        },
        touchTooltipData: LineTouchTooltipData(
          getTooltipItems: (spots) => [
            for (final s in spots)
              LineTooltipItem((segundo ? fl : f).valor(s.y), TextStyle(color: _cor(tema, sb.length + s.barIndex), fontSize: 12)),
          ],
        ),
      ),
      lineBarsData: [
        for (var i = 0; i < sl.length; i++)
          LineChartBarData(
            spots: [
              for (var j = 0; j < n; j++)
                sl[i].valores[j] == null ? FlSpot.nullSpot : FlSpot(j.toDouble(), sl[i].valores[j]!.toDouble()),
            ],
            isCurved: ctx.props['smooth'] == true,
            preventCurveOverShooting: true,
            color: _cor(tema, sb.length + i),
            barWidth: 2,
          ),
      ],
    )),
  ]);
  final legenda = mostrarLegenda(ctx.props['legend'], t.series.length);
  return (grafico: grafico, legenda: legenda ? t.series.map((s) => s.nome).toList() : <String>[], valores: todas, itens: n, formatos: f);
}

_Desenho _pizza(ContextoDoWidget ctx, TemaDoPainel tema, String tipo, double largura) {
  final cat = ctx.papeis.campo('category');
  final campo = ctx.papeis.campo('value');
  final t = tabular(ctx.dados.rows, cat, [?campo]);
  final valores = t.series.firstOrNull?.valores ?? const <num?>[];
  final f = FormatosDoGrafico(ctx, _unidadeDe(ctx, campo));
  final total = valores.fold<num>(0, (s, x) => s + (x ?? 0));
  final rotulos = ctx.props['labels'] != false;
  final legenda = mostrarLegenda(ctx.props['legend'], 1);
  final itens = [for (var i = 0; i < t.categorias.length; i++) (nome: t.categorias[i], valor: valores[i] ?? 0)];
  final numeros = [for (final v in valores) ?v];

  if (tipo == 'funnel') {
    final ordenados = [...itens]..sort((a, b) => b.valor.compareTo(a.valor));
    return (
      grafico: LayoutBuilder(
        builder: (context, c) => GestureDetector(
          // A faixa tocada, pela altura: as faixas dividem a altura por igual.
          onTapUp: ordenados.isEmpty
              ? null
              : (d) => _selecionar(ctx, [for (final i in ordenados) i.nome],
                  (d.localPosition.dy / c.maxHeight * ordenados.length).floor()),
          child: CustomPaint(
            size: Size.infinite,
            painter: _Funil(
              [for (final i in ordenados) (rotulo: rotulos ? '${i.nome}: ${f.valor(i.valor)}' : '', valor: i.valor)],
              tema,
            ),
          ),
        ),
      ),
      legenda: legenda ? ordenados.map((i) => i.nome).toList() : <String>[],
      valores: numeros,
      itens: itens.length,
      formatos: f,
    );
  }

  final grafico = LayoutBuilder(builder: (context, c) {
    final estreito = c.maxWidth < 560;
    final raio = c.biggest.shortestSide / 2 * (estreito ? 0.5 : 0.75);
    final rosca = tipo == 'donut';
    return PieChart(PieChartData(
      pieTouchData: PieTouchData(
        touchCallback: (e, r) {
          if (_toque(e)) _selecionar(ctx, t.categorias, r?.touchedSection?.touchedSectionIndex);
        },
      ),
      sectionsSpace: 1,
      centerSpaceRadius: rosca ? raio * 0.66 : 0,
      sections: [
        for (var i = 0; i < itens.length; i++)
          PieChartSectionData(
            value: itens[i].valor.toDouble(),
            color: _cor(tema, i),
            radius: rosca ? raio * 0.34 : raio,
            showTitle: rotulos,
            title:
                '${itens[i].nome} ${formatarNumero(total == 0 ? 0 : itens[i].valor / total * 100, formato: 'percent', casas: 0, idioma: ctx.idioma)}',
            titleStyle: TextStyle(color: tema.texto, fontSize: 11),
            titlePositionPercentageOffset: rosca ? 1.6 : 1.25,
          ),
      ],
    ));
  });
  return (grafico: grafico, legenda: legenda ? t.categorias : <String>[], valores: numeros, itens: itens.length, formatos: f);
}

class _Funil extends CustomPainter {
  _Funil(this.faixas, this.tema);

  final List<({String rotulo, num valor})> faixas;
  final TemaDoPainel tema;

  @override
  void paint(Canvas canvas, Size size) {
    if (faixas.isEmpty) return;
    // Como no web: o funil à esquerda (4% de margem, 52% de largura) e os rótulos à direita.
    final esquerda = size.width * 0.04;
    final largura = size.width * 0.52;
    final centro = esquerda + largura / 2;
    const vao = 2.0;
    final altura = (size.height - vao * (faixas.length - 1)) / faixas.length;
    final maior = faixas.first.valor == 0 ? 1 : faixas.first.valor;
    double metade(int i) => i >= faixas.length ? 0 : largura * (faixas[i].valor / maior).clamp(0, 1) / 2;
    for (var i = 0; i < faixas.length; i++) {
      final topo = i * (altura + vao);
      final cima = metade(i);
      final baixo = i + 1 < faixas.length ? metade(i + 1) : cima * 0.6;
      final caminho = Path()
        ..moveTo(centro - cima, topo)
        ..lineTo(centro + cima, topo)
        ..lineTo(centro + baixo, topo + altura)
        ..lineTo(centro - baixo, topo + altura)
        ..close();
      canvas.drawPath(caminho, Paint()..color = _cor(tema, i));
      if (faixas[i].rotulo.isEmpty) continue;
      final texto = TextPainter(
        text: TextSpan(text: faixas[i].rotulo, style: TextStyle(color: tema.texto, fontSize: 12)),
        textDirection: TextDirection.ltr,
        maxLines: 1,
        ellipsis: '…',
      )..layout(maxWidth: math.max(0, size.width - (esquerda + largura + 8)));
      texto.paint(canvas, Offset(esquerda + largura + 8, topo + (altura - texto.height) / 2));
    }
  }

  @override
  bool shouldRepaint(_Funil o) => o.faixas != faixas || o.tema != tema;
}

_Desenho _radar(ContextoDoWidget ctx, TemaDoPainel tema) {
  final campos = ctx.papeis.campos['value'] ?? const <String>[];
  final t = tabular(ctx.dados.rows, ctx.papeis.campo('category'), campos);
  final f = FormatosDoGrafico(ctx, _unidadeDe(ctx, campos.firstOrNull));
  final legenda = mostrarLegenda(ctx.props['legend'], t.series.length);
  final grafico = t.categorias.length < 3
      ? const SizedBox.shrink()
      : RadarChart(RadarChartData(
          radarShape: RadarShape.polygon,
          tickCount: 3,
          ticksTextStyle: const TextStyle(color: Colors.transparent, fontSize: 1),
          radarBorderData: BorderSide(color: tema.borda),
          gridBorderData: BorderSide(color: tema.borda),
          tickBorderData: BorderSide(color: tema.borda),
          titleTextStyle: _estiloDoEixo(tema),
          getTitle: (i, _) => RadarChartTitle(text: t.categorias[i]),
          dataSets: [
            for (var i = 0; i < t.series.length; i++)
              RadarDataSet(
                fillColor: _cor(tema, i).withValues(alpha: 0.1),
                borderColor: _cor(tema, i),
                entryRadius: 2,
                dataEntries: [for (final v in t.series[i].valores) RadarEntry(value: (v ?? 0).toDouble())],
              ),
          ],
        ));
  return (
    grafico: grafico,
    legenda: legenda ? t.series.map((s) => s.nome).toList() : <String>[],
    valores: _numeros(t.series),
    itens: t.categorias.length,
    formatos: f,
  );
}

_Desenho _dispersao(ContextoDoWidget ctx, TemaDoPainel tema, double largura) {
  final x = ctx.papeis.campo('x');
  final y = ctx.papeis.campo('y');
  final s = ctx.papeis.campo('series');
  final grupos = <String, List<(num, num)>>{};
  for (final r in ctx.dados.rows) {
    final a = paraNumero(x == null ? null : r[x]);
    final b = paraNumero(y == null ? null : r[y]);
    if (a == null || b == null) continue;
    grupos.putIfAbsent(s == null ? (y ?? '') : _rotulo(r[s]), () => []).add((a, b));
  }
  final f = FormatosDoGrafico(ctx, _unidadeDe(ctx, y));
  final fx = FormatosDoGrafico(ctx, _unidadeDe(ctx, x));
  final nomes = grupos.keys.toList();
  final pontos = grupos.values.expand((p) => p).toList();
  final serieDoPonto = [for (final e in grupos.entries) for (final _ in e.value) e.key];
  final legenda = mostrarLegenda(ctx.props['legend'], grupos.length);
  AxisTitles eixo(FormatosDoGrafico fmt, double reservado) => AxisTitles(
        sideTitles: SideTitles(
          showTitles: true,
          reservedSize: reservado,
          getTitlesWidget: (v, meta) => v == meta.max
              ? const SizedBox.shrink()
              : SideTitleWidget(meta: meta, child: Text(fmt.eixo(v), style: _estiloDoEixo(tema))),
        ),
      );
  final grafico = ScatterChart(ScatterChartData(
    gridData: _grade(tema),
    borderData: FlBorderData(show: false),
    titlesData: FlTitlesData(
      topTitles: const AxisTitles(),
      rightTitles: const AxisTitles(),
      leftTitles: eixo(f, 44),
      bottomTitles: eixo(fx, 24),
    ),
    scatterTouchData: ScatterTouchData(
      // O `select` da dispersão é a série do ponto, como no web.
      touchCallback: (e, r) {
        if (_toque(e) && s != null) _selecionar(ctx, serieDoPonto, r?.touchedSpot?.spotIndex);
      },
      touchTooltipData: ScatterTouchTooltipData(
        getTooltipItems: (p) => ScatterTooltipItem('${fx.valor(p.x)} · ${f.valor(p.y)}',
            textStyle: TextStyle(color: tema.texto, fontSize: 12)),
      ),
    ),
    scatterSpots: [
      for (var g = 0; g < nomes.length; g++)
        for (final p in grupos[nomes[g]]!)
          ScatterSpot(p.$1.toDouble(), p.$2.toDouble(), dotPainter: FlDotCirclePainter(color: _cor(tema, g), radius: 5)),
    ],
  ));
  return (grafico: grafico, legenda: legenda ? nomes : <String>[], valores: [for (final p in pontos) p.$2], itens: pontos.length, formatos: f);
}

Widget _grafico(BuildContext context, ContextoDoWidget ctx, String tipo) {
  final tema = TemaDoPainelEscopo.of(context);
  final titulo = ctx.texto('title');
  return Padding(
    padding: const EdgeInsets.all(8),
    child: LayoutBuilder(builder: (context, c) {
      final largura = math.max(0.0, c.maxWidth);
      final d = switch (tipo) {
        'pie' || 'donut' || 'funnel' => _pizza(ctx, tema, tipo, largura),
        'radar' => _radar(ctx, tema),
        'scatter' => _dispersao(ctx, tema, largura),
        'combo' => _combinado(ctx, tema, largura),
        // A altura do gráfico, sem o título e a legenda (aproximados).
        _ => _cartesiano(ctx, tema, tipo, largura, math.max(0.0, c.maxHeight - 56)),
      };
      return Semantics(
        label: resumoDoGrafico(ctx, tipo, d.valores, d.formatos, d.itens),
        image: true,
        excludeSemantics: true,
        child: Column(children: [
          if (titulo != null)
            Align(
              alignment: Alignment.centerLeft,
              child: Text(titulo, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.secundario, fontSize: 13)),
            ),
          Expanded(
            child: Padding(
              padding: const EdgeInsets.only(top: 8, right: 8),
              child: d.grafico,
            ),
          ),
          if (d.legenda.isNotEmpty) _legenda(tema, d.legenda),
        ]),
      );
    }),
  );
}

const _cartesianas = [Papel('category', obrigatorio: true), Papel('value', obrigatorio: true, multiplo: true), Papel('series')];
const _deUmValor = [Papel('category', obrigatorio: true), Papel('value', obrigatorio: true)];

DefinicaoDeWidget _def(String tipo, List<Papel> papeis) =>
    DefinicaoDeWidget(tipo: tipo, papeis: papeis, construir: (c, ctx) => _grafico(c, ctx, tipo));

/// Os doze gráficos da v1, com os papéis do web.
final graficos = <DefinicaoDeWidget>[
  _def('line', _cartesianas),
  _def('area', _cartesianas),
  _def('column', _cartesianas),
  _def('bar', [..._cartesianas, const Papel('target')]),
  _def('stacked', _cartesianas),
  _def('grouped', _cartesianas),
  _def('pie', _deUmValor),
  _def('donut', _deUmValor),
  _def('radar', const [Papel('category', obrigatorio: true), Papel('value', obrigatorio: true, multiplo: true)]),
  _def('scatter', const [Papel('x', obrigatorio: true), Papel('y', obrigatorio: true), Papel('series')]),
  _def('funnel', _deUmValor),
  _def('combo', const [Papel('category', obrigatorio: true), Papel('value', multiplo: true), Papel('line', multiplo: true)]),
];

