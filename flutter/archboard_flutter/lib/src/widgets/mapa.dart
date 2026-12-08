/// Mapa coroplético do Brasil (tarefa 3.6; ADR-014; ADR-021 e adendo de 08/12/2026), como o `choropleth-br` do web
/// (`widgets/mapa`): por UF, com o recorte do IBGE embutido no pacote, ou por município, com o GeoJSON informado pelo
/// app (`maps.geojson`, chave `br-municipios`). Regiões casadas pelo código do IBGE (`codarea`); crédito "Fonte: IBGE"
/// visível. Desenho próprio, sem dependência: projeção equirretangular corrigida pelo cosseno da latitude média.
library;

import 'dart:convert';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';
import 'formato.dart';
import 'graficos.dart';

// ── unidades da Federação ────────────────────────────────────────────────────

/// Código do IBGE, sigla e nome de cada UF (ADR-021). O recorte usa o código.
const ufs = [
  (codigo: '11', sigla: 'RO', nome: 'Rondônia'),
  (codigo: '12', sigla: 'AC', nome: 'Acre'),
  (codigo: '13', sigla: 'AM', nome: 'Amazonas'),
  (codigo: '14', sigla: 'RR', nome: 'Roraima'),
  (codigo: '15', sigla: 'PA', nome: 'Pará'),
  (codigo: '16', sigla: 'AP', nome: 'Amapá'),
  (codigo: '17', sigla: 'TO', nome: 'Tocantins'),
  (codigo: '21', sigla: 'MA', nome: 'Maranhão'),
  (codigo: '22', sigla: 'PI', nome: 'Piauí'),
  (codigo: '23', sigla: 'CE', nome: 'Ceará'),
  (codigo: '24', sigla: 'RN', nome: 'Rio Grande do Norte'),
  (codigo: '25', sigla: 'PB', nome: 'Paraíba'),
  (codigo: '26', sigla: 'PE', nome: 'Pernambuco'),
  (codigo: '27', sigla: 'AL', nome: 'Alagoas'),
  (codigo: '28', sigla: 'SE', nome: 'Sergipe'),
  (codigo: '29', sigla: 'BA', nome: 'Bahia'),
  (codigo: '31', sigla: 'MG', nome: 'Minas Gerais'),
  (codigo: '32', sigla: 'ES', nome: 'Espírito Santo'),
  (codigo: '33', sigla: 'RJ', nome: 'Rio de Janeiro'),
  (codigo: '35', sigla: 'SP', nome: 'São Paulo'),
  (codigo: '41', sigla: 'PR', nome: 'Paraná'),
  (codigo: '42', sigla: 'SC', nome: 'Santa Catarina'),
  (codigo: '43', sigla: 'RS', nome: 'Rio Grande do Sul'),
  (codigo: '50', sigla: 'MS', nome: 'Mato Grosso do Sul'),
  (codigo: '51', sigla: 'MT', nome: 'Mato Grosso'),
  (codigo: '52', sigla: 'GO', nome: 'Goiás'),
  (codigo: '53', sigla: 'DF', nome: 'Distrito Federal'),
];

final _porSigla = {for (final u in ufs) u.sigla: u.codigo};
final _porCodigo = {for (final u in ufs) u.codigo: u.nome};

/// Código do IBGE da região: no nível UF, sigla vira código e código fica; no de município, sete dígitos.
String? codigoDaRegiao(Object? valor, String nivel) {
  if (valor == null) return null;
  final s = '$valor'.trim().toUpperCase();
  if (nivel == 'uf') {
    return _porSigla[s] ?? (_porCodigo.containsKey(s) ? s : null);
  }
  return RegExp(r'^\d{7}$').hasMatch(s) ? s : null;
}

/// Nome da UF pelo código.
String? nomeDaUf(String codigo) => _porCodigo[codigo];

/// Uma região com dado: o código, o valor de origem (o que vai no `select`) e a soma dos valores.
typedef RegiaoDoMapa = ({String codigo, Object? origem, num valor});

/// Linhas com a mesma região somam; região irreconhecível ou valor que não é número ficam de fora.
List<RegiaoDoMapa> regioesDoMapa(
  List<Map<String, dynamic>> linhas,
  String campoDaRegiao,
  String campoDoValor,
  String nivel,
) {
  final porCodigo = <String, RegiaoDoMapa>{};
  for (final r in linhas) {
    final codigo = codigoDaRegiao(r[campoDaRegiao], nivel);
    final n = paraNumero(r[campoDoValor]);
    if (codigo == null || n == null) continue;
    final antes = porCodigo[codigo];
    porCodigo[codigo] = (
      codigo: codigo,
      origem: antes?.origem ?? r[campoDaRegiao],
      valor: (antes?.valor ?? 0) + n,
    );
  }
  return porCodigo.values.toList();
}

// ── recorte (GeoJSON) ────────────────────────────────────────────────────────

/// Uma feição do recorte: o código (`codarea`) e os anéis dos polígonos, em longitude e latitude.
class FeicaoDoMapa {
  const FeicaoDoMapa(this.codigo, this.aneis);
  final String codigo;
  final List<List<Offset>> aneis;
}

/// Um recorte pronto para desenhar: as feições e os limites, já projetados.
class RecorteDoMapa {
  RecorteDoMapa._(this.feicoes, this.limites);

  /// Lê um GeoJSON (`FeatureCollection` com `Polygon` e `MultiPolygon`). A projeção é equirretangular, com a
  /// longitude multiplicada pelo cosseno da latitude média, para o país não sair achatado.
  factory RecorteDoMapa.doGeoJson(Object? geo) {
    final brutas = <(String, List<List<List<double>>>)>[];
    final features = geo is Map && geo['features'] is List
        ? geo['features'] as List
        : const [];
    for (final f in features) {
      if (f is! Map) continue;
      final codigo = f['properties'] is Map
          ? (f['properties'] as Map)['codarea']
          : null;
      final g = f['geometry'];
      if (codigo == null || g is! Map || g['coordinates'] is! List) continue;
      final poligonos = switch (g['type']) {
        'Polygon' => [g['coordinates'] as List],
        'MultiPolygon' => [for (final p in g['coordinates'] as List) p as List],
        _ => const <List>[],
      };
      final aneis = [
        for (final p in poligonos)
          for (final anel in p)
            [
              for (final c in anel as List)
                if (c is List && c.length >= 2 && c[0] is num && c[1] is num)
                  [(c[0] as num).toDouble(), (c[1] as num).toDouble()],
            ],
      ];
      brutas.add(('$codigo', aneis));
    }
    var minLat = double.infinity, maxLat = -double.infinity;
    for (final (_, aneis) in brutas) {
      for (final a in aneis) {
        for (final c in a) {
          minLat = math.min(minLat, c[1]);
          maxLat = math.max(maxLat, c[1]);
        }
      }
    }
    final fator = minLat.isFinite
        ? math.cos((minLat + maxLat) / 2 * math.pi / 180)
        : 1.0;
    var limites = Rect.zero;
    var primeiro = true;
    final feicoes = <FeicaoDoMapa>[];
    for (final (codigo, aneis) in brutas) {
      final projetados = [
        for (final a in aneis) [for (final c in a) Offset(c[0] * fator, -c[1])],
      ];
      for (final a in projetados) {
        for (final p in a) {
          limites = primeiro
              ? Rect.fromPoints(p, p)
              : limites.expandToInclude(Rect.fromPoints(p, p));
          primeiro = false;
        }
      }
      feicoes.add(FeicaoDoMapa(codigo, projetados));
    }
    return RecorteDoMapa._(feicoes, limites);
  }

  final List<FeicaoDoMapa> feicoes;
  final Rect limites;

  /// Os caminhos de cada feição na área [tamanho], centrados e na proporção do recorte.
  Map<String, Path> caminhos(Size tamanho) {
    if (limites.width <= 0 || limites.height <= 0 || tamanho.isEmpty) {
      return const {};
    }
    final escala = math.min(
      tamanho.width / limites.width,
      tamanho.height / limites.height,
    );
    final dx =
        (tamanho.width - limites.width * escala) / 2 - limites.left * escala;
    final dy =
        (tamanho.height - limites.height * escala) / 2 - limites.top * escala;
    final saida = <String, Path>{};
    for (final f in feicoes) {
      final p = saida.putIfAbsent(
        f.codigo,
        () => Path()..fillType = PathFillType.evenOdd,
      );
      for (final a in f.aneis) {
        if (a.length < 3) continue;
        p.addPolygon([
          for (final o in a) Offset(o.dx * escala + dx, o.dy * escala + dy),
        ], true);
      }
    }
    return saida;
  }
}

/// Caminho do asset do recorte de UF: no app, com o prefixo do pacote; nos testes do próprio pacote, sem.
const _assetDasUfs = [
  'packages/archboard_flutter/assets/br-uf.json',
  'assets/br-uf.json',
];

Future<RecorteDoMapa>? _ufs;

/// O recorte das UFs depois de lido: o próximo mapa desenha sem esperar.
RecorteDoMapa? _ufsLidas;

/// O recorte das UFs, lido uma vez do asset do pacote.
Future<RecorteDoMapa> recorteDasUfs() => _ufs ??= () async {
  for (final caminho in _assetDasUfs) {
    try {
      return _ufsLidas = RecorteDoMapa.doGeoJson(
        jsonDecode(await rootBundle.loadString(caminho)),
      );
    } on FlutterError {
      continue;
    }
  }
  throw StateError('recorte das UFs ausente');
}();

final _municipios = Expando<RecorteDoMapa>();

/// O recorte de municípios informado pelo app, lido uma vez por objeto.
RecorteDoMapa? recorteDosMunicipios(Object? geo) =>
    geo is Map ? (_municipios[geo] ??= RecorteDoMapa.doGeoJson(geo)) : null;

// ── widget ───────────────────────────────────────────────────────────────────

class _Mapa extends StatefulWidget {
  const _Mapa(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Mapa> createState() => _MapaState();
}

class _MapaState extends State<_Mapa> {
  /// A região tocada: o nome e o valor aparecem no alto do mapa, como a dica do web.
  String? _tocada;

  String get _nivel =>
      widget.ctx.props['level'] == 'municipio' ? 'municipio' : 'uf';

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final campoDaRegiao = ctx.papeis.campo('region');
    final campoDoValor = ctx.papeis.campo('value');
    final regioes = campoDaRegiao == null || campoDoValor == null
        ? const <RegiaoDoMapa>[]
        : regioesDoMapa(ctx.dados.rows, campoDaRegiao, campoDoValor, _nivel);
    final f = FormatosDoGrafico(
      ctx,
      campoDoValor == null
          ? null
          : ctx.dados.fields
                .where((x) => x.field == campoDoValor)
                .firstOrNull
                ?.unit,
    );
    final valores = [for (final r in regioes) r.valor];
    final titulo = ctx.texto('title');
    final pequeno = TextStyle(color: tema.secundario, fontSize: 11);

    final recorte = _nivel == 'uf'
        ? null
        : recorteDosMunicipios(ctx.recortes['br-municipios']);
    final Widget corpo = _nivel == 'municipio' && recorte == null
        ? Center(
            child: Text(
              ctx.traducao('widget.mapa.sem-recorte'),
              key: const ValueKey('map-no-geojson'),
              textAlign: TextAlign.center,
              style: TextStyle(color: tema.secundario, fontSize: 13),
            ),
          )
        : FutureBuilder<RecorteDoMapa>(
            future: recorte == null ? recorteDasUfs() : Future.value(recorte),
            initialData: recorte ?? _ufsLidas,
            builder: (context, s) => s.data == null
                ? const SizedBox.expand()
                : _desenho(s.data!, regioes, valores, f, tema, campoDaRegiao),
          );

    final legenda =
        mostrarLegenda(ctx.props['legend'] ?? 'true', 2) && valores.isNotEmpty;
    return Semantics(
      label: resumoDoGrafico(ctx, 'choropleth-br', valores, f, regioes.length),
      image: true,
      child: Padding(
        padding: const EdgeInsets.all(8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (titulo != null)
              Text(
                titulo,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(color: tema.secundario, fontSize: 13),
              ),
            Expanded(child: corpo),
            Row(
              children: [
                if (legenda)
                  _Legenda(
                    de: _inicio(tema),
                    ate: _fim(tema),
                    min: f.valor(valores.reduce(math.min)),
                    max: f.valor(valores.reduce(math.max)),
                    estilo: pequeno,
                  ),
                const Spacer(),
                Text(
                  ctx.traducao('widget.mapa.fonte'),
                  key: const ValueKey('map-credit'),
                  style: pequeno,
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Color _fim(TemaDoPainel tema) =>
      tema.paleta.isEmpty ? tema.primaria : tema.paleta.first;

  /// Início da escala: 15% da cor da série sobre o fundo, como o `mix` do web.
  Color _inicio(TemaDoPainel tema) => Color.lerp(tema.fundo, _fim(tema), 0.15)!;

  Widget _desenho(
    RecorteDoMapa recorte,
    List<RegiaoDoMapa> regioes,
    List<num> valores,
    FormatosDoGrafico f,
    TemaDoPainel tema,
    String? campoDaRegiao,
  ) {
    final porCodigo = {for (final r in regioes) r.codigo: r};
    final min = valores.isEmpty ? 0 : valores.reduce(math.min);
    final max = valores.isEmpty ? 0 : valores.reduce(math.max);
    Color cor(String codigo) {
      final r = porCodigo[codigo];
      if (r == null) return Color.lerp(tema.superficie, tema.borda, 0.6)!;
      final t = max == min ? 1.0 : (r.valor - min) / (max - min);
      return Color.lerp(_inicio(tema), _fim(tema), t.toDouble())!;
    }

    final tocada = _tocada == null ? null : porCodigo[_tocada];
    final nome = _tocada == null
        ? null
        : (_nivel == 'uf' ? nomeDaUf(_tocada!) : null) ??
              '${tocada?.origem ?? _tocada}';
    return LayoutBuilder(
      builder: (context, c) {
        final tamanho = Size(c.maxWidth, c.maxHeight);
        final caminhos = recorte.caminhos(tamanho);
        return Stack(
          children: [
            GestureDetector(
              key: const ValueKey('map-canvas'),
              behavior: HitTestBehavior.opaque,
              onTapUp: (d) {
                final codigo = caminhos.entries
                    .where((e) => e.value.contains(d.localPosition))
                    .firstOrNull
                    ?.key;
                setState(() => _tocada = codigo);
                final r = codigo == null ? null : porCodigo[codigo];
                if (r != null && campoDaRegiao != null) {
                  widget.ctx.emitir('select', r.origem);
                }
              },
              child: CustomPaint(
                size: tamanho,
                painter: _PintorDoMapa(
                  caminhos,
                  cor,
                  tema.superficie,
                  _tocada,
                  tema.primaria,
                ),
              ),
            ),
            if (nome != null)
              Positioned(
                top: 0,
                right: 0,
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: tema.superficie,
                    border: Border.all(color: tema.borda),
                    borderRadius: BorderRadius.circular(4),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 6,
                      vertical: 2,
                    ),
                    child: Text(
                      '$nome: ${tocada == null ? '—' : f.valor(tocada.valor)}',
                      key: const ValueKey('map-tooltip'),
                      style: TextStyle(color: tema.texto, fontSize: 12),
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}

class _PintorDoMapa extends CustomPainter {
  _PintorDoMapa(
    this.caminhos,
    this.cor,
    this.borda,
    this.destaque,
    this.corDoDestaque,
  );
  final Map<String, Path> caminhos;
  final Color Function(String codigo) cor;
  final Color borda;
  final String? destaque;
  final Color corDoDestaque;

  @override
  void paint(Canvas canvas, Size size) {
    final linha = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 0.5
      ..color = borda;
    for (final e in caminhos.entries) {
      canvas.drawPath(e.value, Paint()..color = cor(e.key));
      canvas.drawPath(e.value, linha);
    }
    final d = destaque == null ? null : caminhos[destaque];
    if (d != null) {
      canvas.drawPath(
        d,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 2
          ..color = corDoDestaque,
      );
    }
  }

  @override
  bool shouldRepaint(_PintorDoMapa antigo) =>
      antigo.caminhos != caminhos ||
      antigo.destaque != destaque ||
      antigo.borda != borda ||
      antigo.cor != cor;
}

/// A escala de cores, do menor ao maior valor.
class _Legenda extends StatelessWidget {
  const _Legenda({
    required this.de,
    required this.ate,
    required this.min,
    required this.max,
    required this.estilo,
  });
  final Color de, ate;
  final String min, max;
  final TextStyle estilo;

  @override
  Widget build(BuildContext context) => Row(
    key: const ValueKey('map-legend'),
    mainAxisSize: MainAxisSize.min,
    children: [
      Text(min, style: estilo),
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 4),
        child: Container(
          width: 64,
          height: 8,
          decoration: BoxDecoration(
            gradient: LinearGradient(colors: [de, ate]),
            borderRadius: BorderRadius.circular(2),
          ),
        ),
      ),
      Text(max, style: estilo),
    ],
  );
}

Widget _mapa(BuildContext context, ContextoDoWidget ctx) => _Mapa(ctx);

/// O mapa coroplético, com os papéis do web.
const mapa = DefinicaoDeWidget(
  tipo: 'choropleth-br',
  papeis: [
    Papel('region', obrigatorio: true),
    Papel('value', obrigatorio: true),
  ],
  categoria: 'map',
  construir: _mapa,
);
