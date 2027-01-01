/// Tabela de dados e ranking (tarefa 3.3), com as regras do web (`web/archboard-react/src/widgets/tabelas/`): a soma
/// por categoria do ranking, a ordenação numérica ou por texto no idioma, a paginação e o texto de cada célula.
library;

import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';
import 'formato.dart';

// ── ranking ──────────────────────────────────────────────────────────────────

/// Soma por categoria, do maior para o menor, até [limite] (no mínimo um). Linha sem número não entra.
List<({String nome, num valor})> itensDoRanking(
    List<Map<String, dynamic>> linhas, String? categoria, String? valor, int limite) {
  if (categoria == null || valor == null) return const [];
  final somas = <String, num>{};
  for (final r in linhas) {
    final n = paraNumero(r[valor]);
    if (n == null) continue;
    final k = '${r[categoria] ?? ''}';
    somas[k] = (somas[k] ?? 0) + n;
  }
  final itens = [for (final e in somas.entries) (nome: e.key, valor: e.value)]
    ..sort((a, b) => b.valor.compareTo(a.valor));
  return itens.take(math.max(1, limite)).toList();
}

/// Uma linha do ranking: posição nula não mostra número, e valor nulo aparece como "—".
typedef LinhaDoRanking = ({num? posicao, String nome, num? valor});

/// Com `asReceived`, as linhas como vieram, sem somar nem ordenar: a posição é a do campo [posicao] ou, sem ele, a ordem
/// da linha. Quem calculou a ordem foi o servidor.
List<LinhaDoRanking> linhasRecebidas(
    List<Map<String, dynamic>> linhas, String? categoria, String? valor, String? posicao, int limite) {
  if (categoria == null || valor == null) return const [];
  return [
    for (final (i, r) in linhas.take(math.max(1, limite)).indexed)
      (
        posicao: posicao == null ? i + 1 : paraNumero(r[posicao]),
        nome: '${r[categoria] ?? ''}',
        valor: paraNumero(r[valor]),
      ),
  ];
}

String? _formato(Map<String, dynamic> p) => p['format'] is String ? p['format'] as String : null;
int? _casas(Map<String, dynamic> p) => p['decimals'] is num ? (p['decimals'] as num).toInt() : null;
String? _unidade(ContextoDoWidget ctx, String? campo) =>
    campo == null ? null : ctx.dados.fields.where((f) => f.field == campo).firstOrNull?.unit;

Widget? _titulo(ContextoDoWidget ctx, TemaDoPainel tema) {
  final t = ctx.texto('title');
  return t == null
      ? null
      : Padding(
          padding: const EdgeInsets.only(bottom: 4),
          child: Text(t, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.secundario, fontSize: 13)),
        );
}

const _numerico = [FontFeature.tabularFigures()];

Widget _ranking(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final p = ctx.props;
  final cat = ctx.papeis.campo('category');
  final val = ctx.papeis.campo('value');
  final limite = p['limit'] is num ? (p['limit'] as num).floor() : 10;
  final List<LinhaDoRanking> itens = p['asReceived'] == true
      ? linhasRecebidas(ctx.dados.rows, cat, val, ctx.papeis.campo('position'), limite)
      : [
          for (final (i, it) in itensDoRanking(ctx.dados.rows, cat, val, limite).indexed)
            (posicao: i + 1, nome: it.nome, valor: it.valor),
        ];
  final maior = itens.fold<num>(0, (m, i) => math.max(m, i.valor ?? 0));
  final barras = p['bars'] != false;
  final titulo = _titulo(ctx, tema);
  final cor = tema.paleta.isEmpty ? tema.primaria : tema.paleta.first;
  return Padding(
    padding: const EdgeInsets.all(8),
    child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      ?titulo,
      Expanded(
        child: ListView.builder(
          itemCount: itens.length,
          itemBuilder: (context, i) {
            final it = itens[i];
            final valor = formatarNumero(it.valor,
                formato: _formato(p) ?? 'number', casas: _casas(p), unidade: _unidade(ctx, val), idioma: ctx.idioma);
            final posicao = it.posicao == null ? '' : formatarNumero(it.posicao, formato: 'integer', idioma: ctx.idioma);
            return MergeSemantics(
              child: InkWell(
                onTap: () => ctx.emitir('select', it.nome),
                child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 4),
                child: Row(children: [
                  SizedBox(
                    width: 28,
                    child: Text(posicao, style: TextStyle(color: tema.secundario, fontFeatures: _numerico, fontSize: 13)),
                  ),
                  Expanded(
                    flex: 6,
                    child: Text(it.nome, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.texto, fontSize: 13)),
                  ),
                  if (barras)
                    Expanded(
                      flex: 4,
                      child: ExcludeSemantics(
                        child: Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(4),
                            child: LinearProgressIndicator(
                              value: maior > 0 ? math.max(0, (it.valor ?? 0) / maior).toDouble() : 0,
                              minHeight: 8,
                              color: cor,
                              backgroundColor: tema.borda,
                            ),
                          ),
                        ),
                      ),
                    ),
                  Text(valor, style: TextStyle(color: tema.texto, fontFeatures: _numerico, fontSize: 13)),
                ]),
                ),
              ),
            );
          },
        ),
      ),
    ]),
  );
}

const ranking = DefinicaoDeWidget(
  tipo: 'ranking',
  papeis: [Papel('category', obrigatorio: true), Papel('value', obrigatorio: true), Papel('position')],
  construir: _ranking,
);

// ── tabela de dados ──────────────────────────────────────────────────────────

/// Uma coluna da tabela: o campo, o cabeçalho e o formato.
typedef ColunaDaTabela = ({String campo, String rotulo, String? formato, int? casas});

/// As colunas pedidas em `columns` ou, sem elas, todos os campos da resposta (ou as chaves da primeira linha).
List<ColunaDaTabela> colunasDaTabela(ContextoDoWidget ctx) {
  final pedidas = ctx.props['columns'];
  if (pedidas is List && pedidas.isNotEmpty) {
    return [
      for (final c in pedidas)
        if (c is Map && c['field'] is String)
          (
            campo: c['field'] as String,
            rotulo: textoNoIdioma(c['label'], ctx.idioma) ?? c['field'] as String,
            formato: c['format'] is String ? c['format'] as String : null,
            casas: c['decimals'] is num ? (c['decimals'] as num).toInt() : null,
          ),
    ];
  }
  final nomes = ctx.dados.fields.isNotEmpty
      ? ctx.dados.fields.map((f) => f.field)
      : (ctx.dados.rows.firstOrNull?.keys ?? const <String>[]);
  return [for (final n in nomes) (campo: n, rotulo: n, formato: null, casas: null)];
}

/// O texto da célula: data pelo tipo do campo, número formatado (sempre que é número; o texto que parece número, só com formato pedido) ou o
/// valor como texto.
String textoDaCelula(Object? v, {String? tipo, String? formato, int? casas, String? unidade, required String idioma}) {
  if (v == null) return '';
  final data = formatarData(v, tipo: tipo, idioma: idioma);
  if (data != null) return data;
  if (v is! bool && paraNumero(v) != null && (v is num || formato != null)) {
    return formatarNumero(v, formato: formato, casas: casas, unidade: unidade, idioma: idioma);
  }
  return '$v';
}

/// Ordena por [campo]: números como números, o resto como texto (sem diferenciar maiúsculas). Estável.
List<Map<String, dynamic>> ordenarLinhas(List<Map<String, dynamic>> linhas, String campo, {required bool crescente}) {
  int comparar(Map<String, dynamic> a, Map<String, dynamic> b) {
    final x = a[campo], y = b[campo];
    final nx = paraNumero(x), ny = paraNumero(y);
    final r = nx != null && ny != null ? nx.compareTo(ny) : '${x ?? ''}'.toLowerCase().compareTo('${y ?? ''}'.toLowerCase());
    return crescente ? r : -r;
  }

  final indexadas = [for (var i = 0; i < linhas.length; i++) (i, linhas[i])]
    ..sort((a, b) {
      final r = comparar(a.$2, b.$2);
      return r != 0 ? r : a.$1.compareTo(b.$1);
    });
  return [for (final e in indexadas) e.$2];
}

class _TabelaDeDados extends StatefulWidget {
  const _TabelaDeDados(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_TabelaDeDados> createState() => _TabelaDeDadosState();
}

class _TabelaDeDadosState extends State<_TabelaDeDados> {
  String? _ordem;
  bool _crescente = true;
  int _pagina = 0;

  void _ordenar(String campo) => setState(() {
        if (_ordem == campo && _crescente) {
          _crescente = false;
        } else if (_ordem == campo) {
          _ordem = null;
        } else {
          _ordem = campo;
          _crescente = true;
        }
        _pagina = 0;
      });

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final p = ctx.props;
    final colunas = colunasDaTabela(ctx);
    final ordenavel = p['sortable'] != false;
    final listrada = p['striped'] == true;
    final porPagina = math.max(1, p['pageSize'] is num ? (p['pageSize'] as num).floor() : 10);
    final linhas = _ordem == null ? ctx.dados.rows : ordenarLinhas(ctx.dados.rows, _ordem!, crescente: _crescente);
    final paginas = math.max(1, (linhas.length / porPagina).ceil());
    final pagina = math.min(_pagina, paginas - 1);
    final daPagina = linhas.skip(pagina * porPagina).take(porPagina).toList();
    // Coluna numérica pela primeira linha com valor: cabeçalho e células à direita.
    final numericas = {
      for (final c in colunas)
        if (ctx.dados.rows.map((r) => r[c.campo]).firstWhere((v) => v != null, orElse: () => null) is num) c.campo,
    };
    final estiloDoCabecalho = TextStyle(color: tema.secundario, fontSize: 12, fontWeight: FontWeight.w600);
    final estilo = TextStyle(color: tema.texto, fontSize: 13);
    final titulo = _titulo(ctx, tema);

    Widget cabecalho(ColunaDaTabela c) {
      final seta = _ordem == c.campo ? (_crescente ? ' ▲' : ' ▼') : '';
      final texto = Text('${c.rotulo}$seta', style: estiloDoCabecalho);
      if (!ordenavel) return texto;
      return Semantics(
        button: true,
        label: ctx.traducao('widget.tabela.ordenar', {'column': c.rotulo}),
        excludeSemantics: true,
        child: InkWell(onTap: () => _ordenar(c.campo), child: texto),
      );
    }

    final tabela = DataTable(
      headingRowHeight: 32,
      dataRowMinHeight: 28,
      dataRowMaxHeight: 32,
      horizontalMargin: 8,
      columnSpacing: 16,
      dividerThickness: 0.5,
      headingRowColor: WidgetStatePropertyAll(tema.superficie),
      columns: [
        for (final c in colunas) DataColumn(label: cabecalho(c), numeric: numericas.contains(c.campo)),
      ],
      rows: [
        for (var i = 0; i < daPagina.length; i++)
          DataRow(
            color: listrada && i.isOdd ? WidgetStatePropertyAll(tema.borda.withValues(alpha: 0.3)) : null,
            cells: [
              for (final c in colunas)
                DataCell(
                  onTap: () => ctx.emitir('select', daPagina[i][c.campo]),
                  Text(
                  textoDaCelula(daPagina[i][c.campo],
                      tipo: ctx.dados.fields.where((f) => f.field == c.campo).firstOrNull?.type, formato: c.formato, casas: c.casas, unidade: _unidade(ctx, c.campo), idioma: ctx.idioma),
                  style: daPagina[i][c.campo] is num ? estilo.copyWith(fontFeatures: _numerico) : estilo,
                ),
                ),
            ],
          ),
      ],
    );

    return Padding(
      padding: const EdgeInsets.all(8),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        ?titulo,
        Expanded(
          child: SingleChildScrollView(
            child: SingleChildScrollView(scrollDirection: Axis.horizontal, child: tabela),
          ),
        ),
        if (paginas > 1)
          Row(children: [
            Expanded(
              child: Text(
                ctx.traducao('widget.tabela.linhas', {'n': formatarNumero(linhas.length, formato: 'integer', idioma: ctx.idioma)}),
                style: TextStyle(color: tema.secundario, fontSize: 12),
              ),
            ),
            IconButton(
              tooltip: ctx.traducao('widget.tabela.anterior'),
              onPressed: pagina > 0 ? () => setState(() => _pagina = pagina - 1) : null,
              icon: const Icon(Icons.chevron_left),
            ),
            Text(ctx.traducao('widget.tabela.pagina', {'n': pagina + 1}), style: TextStyle(color: tema.secundario, fontSize: 12)),
            IconButton(
              tooltip: ctx.traducao('widget.tabela.proxima'),
              onPressed: pagina < paginas - 1 ? () => setState(() => _pagina = pagina + 1) : null,
              icon: const Icon(Icons.chevron_right),
            ),
          ]),
      ]),
    );
  }
}

const tabelaDeDados = DefinicaoDeWidget(tipo: 'data-table', construir: _construirTabela);

Widget _construirTabela(BuildContext context, ContextoDoWidget ctx) => _TabelaDeDados(ctx);
