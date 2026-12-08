/// Barra de filtros do visualizador (tarefa 4.1; RFC-004, seção 1.2), com as regras do web
/// (`web/archboard-react/src/visualizador/filtros.tsx`): um controle por item de `filters`, conforme o tipo da variável
/// e as `options` dela. A escolha vale sobre as outras origens, só nesta instância do visualizador.
library;

import 'package:flutter/material.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import '../i18n/traducao.dart';
import '../modelo/painel.g.dart';
import 'periodo.dart';
import 'tema.dart';

typedef OpcaoDeFiltro = ({String valor, String rotulo});

/// As opções declaradas na variável (`options`), normalizadas; nulo sem `options`.
List<OpcaoDeFiltro>? opcoesDaVariavel(Variable v) {
  final bruto = v.extras['options'];
  if (bruto is! List) return null;
  return [
    for (final o in bruto)
      if (o is Map && o.containsKey('value'))
        (valor: '${o['value']}', rotulo: o['label'] is String ? o['label'] as String : '${o['value']}'),
  ];
}

/// O rótulo da variável: `label` (texto ou por idioma) ou a chave.
String rotuloDaVariavel(Variable v, String idioma) {
  final l = v.extras['label'];
  if (l is String) return l;
  if (l is Map) {
    for (final c in cadeiaDeIdiomas(idioma, l.keys.map((k) => '$k').toList())) {
      if (l[c] is String) return l[c] as String;
    }
  }
  return v.key;
}

var _datasCarregadas = false;

/// Os nomes dos meses vêm dos dados locais do `intl`, que a inicialização carrega na hora (o `Future` já volta pronto).
void _nomesDosMeses() {
  if (_datasCarregadas) return;
  initializeDateFormatting();
  _datasCarregadas = true;
}

/// Os presets de período e os últimos 12 meses, com o rótulo no idioma do app.
List<OpcaoDeFiltro> opcoesDePeriodo(DateTime hoje, String idioma, Traducao t) {
  _nomesDosMeses();
  final fmt = DateFormat.yMMMM(idioma.replaceAll('-', '_'));
  return [
    for (final p in presetsDePeriodo) (valor: p, rotulo: t('periodo.$p')),
    for (var i = 0; i < 12; i++)
      () {
        final d = DateTime(hoje.year, hoje.month - i, 1);
        final r = fmt.format(d);
        return (
          valor: '${d.year}-${d.month.toString().padLeft(2, '0')}',
          rotulo: r.isEmpty ? r : r[0].toUpperCase() + r.substring(1),
        );
      }(),
  ];
}

/// A opção de período escolhida: a do valor bruto ou, sem ela, a que dá o mesmo intervalo.
String? periodoEscolhido(List<OpcaoDeFiltro> opcoes, Object? bruto, Object? atual, DateTime hoje) {
  if (opcoes.any((o) => o.valor == bruto)) return bruto as String;
  if (atual is! Map) return null;
  for (final o in opcoes) {
    final p = paraPeriodo(o.valor, hoje);
    if (p != null && p['inicio'] == atual['inicio'] && p['fim'] == atual['fim']) return o.valor;
  }
  return null;
}

class BarraDeFiltros extends StatelessWidget {
  const BarraDeFiltros({
    super.key,
    required this.painel,
    required this.valores,
    required this.brutos,
    required this.definir,
    required this.hoje,
    required this.traducao,
    required this.idioma,
  });

  final Dashboard painel;

  /// Os valores resolvidos das variáveis.
  final Map<String, Object?> valores;

  /// O valor que venceu, antes de normalizar (ex.: "thisMonth"), para mostrar a opção escolhida.
  final Map<String, Object?> brutos;
  final void Function(String chave, Object? valor) definir;
  final DateTime hoje;
  final Traducao traducao;
  final String idioma;

  @override
  Widget build(BuildContext context) {
    final tema = TemaDoPainelEscopo.of(context);
    final variaveis = {for (final v in painel.variables ?? const <Variable>[]) v.key: v};
    final controles = <Widget>[
      for (final f in painel.filters ?? const <Filter>[])
        if (variaveis[f.variable] case final v?) _controle(context, f, v, tema),
    ];
    if (controles.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.fromLTRB(8, 8, 8, 0),
      child: Wrap(spacing: 8, runSpacing: 8, crossAxisAlignment: WrapCrossAlignment.end, children: controles),
    );
  }

  Widget _controle(BuildContext context, Filter f, Variable v, TemaDoPainel tema) {
    final rotulo = rotuloDaVariavel(v, idioma);
    final chave = Key('filter-${f.id}');
    final atual = valores[v.key];
    final opcoes = opcoesDaVariavel(v);

    Widget lista(List<OpcaoDeFiltro> ops, String? escolhido, void Function(String) mudar) => SizedBox(
          key: chave,
          width: 200,
          child: DropdownButtonFormField<String>(
            key: ValueKey(escolhido),
            initialValue: escolhido,
            isExpanded: true,
            isDense: true,
            decoration: InputDecoration(labelText: rotulo, isDense: true, border: const OutlineInputBorder()),
            items: [for (final o in ops) DropdownMenuItem(value: o.valor, child: Text(o.rotulo, overflow: TextOverflow.ellipsis))],
            onChanged: (x) {
              if (x != null) mudar(x);
            },
          ),
        );

    if (v.type == 'dateRange') {
      final ops = opcoesDePeriodo(hoje, idioma, traducao);
      return lista(ops, periodoEscolhido(ops, brutos[v.key], atual, hoje), (x) => definir(v.key, x));
    }
    if (v.type == 'list' && opcoes != null) {
      final sel = atual is List ? atual.map((e) => '$e').toSet() : <String>{};
      final texto = sel.isEmpty
          ? traducao('filtro.todos')
          : opcoes.where((o) => sel.contains(o.valor)).map((o) => o.rotulo).join(', ');
      return SizedBox(
        width: 200,
        child: InkWell(
          key: chave,
          onTap: () async {
            final novo = await showDialog<Set<String>>(
              context: context,
              builder: (_) => EscolhaMultipla(titulo: rotulo, opcoes: opcoes, escolhidos: sel),
            );
            if (novo != null) definir(v.key, novo.isEmpty ? null : [for (final o in opcoes) if (novo.contains(o.valor)) o.valor]);
          },
          child: InputDecorator(
            decoration: InputDecoration(labelText: rotulo, isDense: true, border: const OutlineInputBorder()),
            child: Text(texto, maxLines: 1, overflow: TextOverflow.ellipsis),
          ),
        ),
      );
    }
    if (opcoes != null) {
      final escolhido = atual == null || !opcoes.any((o) => o.valor == '$atual') ? null : '$atual';
      return lista(opcoes, escolhido, (x) => definir(v.key, v.type == 'number' ? num.tryParse(x) : x));
    }
    if (v.type == 'boolean') {
      return Row(mainAxisSize: MainAxisSize.min, children: [
        Text(rotulo, style: TextStyle(color: tema.texto, fontSize: 13)),
        Switch(key: chave, value: atual == true, onChanged: (x) => definir(v.key, x)),
      ]);
    }
    if (v.type == 'date') {
      return SizedBox(
        width: 160,
        child: InkWell(
          key: chave,
          onTap: () async {
            final inicial = DateTime.tryParse('${atual ?? ''}') ?? hoje;
            final d = await showDatePicker(
                context: context, initialDate: inicial, firstDate: DateTime(hoje.year - 20), lastDate: DateTime(hoje.year + 5));
            if (d != null) definir(v.key, dataIso(d));
          },
          child: InputDecorator(
            decoration: InputDecoration(labelText: rotulo, isDense: true, border: const OutlineInputBorder()),
            child: Text(atual is String ? atual : ''),
          ),
        ),
      );
    }
    final numero = v.type == 'number';
    return SizedBox(
      key: chave,
      width: 160,
      child: TextFormField(
        key: ValueKey(atual),
        initialValue: atual == null ? '' : '$atual',
        keyboardType: numero ? TextInputType.number : TextInputType.text,
        decoration: InputDecoration(labelText: rotulo, isDense: true, border: const OutlineInputBorder()),
        // Aplica ao confirmar, e não a cada tecla: cada valor novo é uma chamada de dados.
        onFieldSubmitted: (x) => definir(v.key, x.isEmpty ? null : (numero ? num.tryParse(x) : x)),
      ),
    );
  }
}

/// Diálogo de escolha de várias opções; devolve as escolhidas ao confirmar (filtros e controle `select` múltiplo).
class EscolhaMultipla extends StatefulWidget {
  const EscolhaMultipla({super.key, required this.titulo, required this.opcoes, required this.escolhidos});
  final String titulo;
  final List<OpcaoDeFiltro> opcoes;
  final Set<String> escolhidos;

  @override
  State<EscolhaMultipla> createState() => _EscolhaMultiplaState();
}

class _EscolhaMultiplaState extends State<EscolhaMultipla> {
  late final Set<String> _sel = {...widget.escolhidos};

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: Text(widget.titulo),
        content: SizedBox(
          width: 320,
          child: ListView(shrinkWrap: true, children: [
            for (final o in widget.opcoes)
              CheckboxListTile(
                value: _sel.contains(o.valor),
                title: Text(o.rotulo),
                onChanged: (x) => setState(() => x == true ? _sel.add(o.valor) : _sel.remove(o.valor)),
              ),
          ]),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(_sel),
            child: Text(MaterialLocalizations.of(context).okButtonLabel),
          ),
        ],
      );
}
