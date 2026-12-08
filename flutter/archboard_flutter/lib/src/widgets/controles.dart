/// Controles (tarefa 3.4; RFC-003, seção 4.1; spec widgets, "Controles"): `select`, `date-range`, `search`, `button` e
/// `switch`, como os do web (`widgets/controles`). O controle não lê nem grava variável direto: recebe o valor atual em
/// `value` e as opções em `options` (o visualizador preenche a partir de `variable`) e emite `change` com o valor novo.
library;

import 'dart:async';

import 'package:clock/clock.dart';
import 'package:flutter/material.dart';

import '../visualizador/filtros.dart';
import 'contrato.dart';

/// Espera entre a última tecla do `search` e a gravação (RFC-003, seção 4.1).
const esperaDaBusca = Duration(milliseconds: 300);

/// As opções que o visualizador preencheu (`[{value, label}]`).
List<OpcaoDeFiltro> opcoesDoControle(ContextoDoWidget ctx) => [
      for (final o in (ctx.props['options'] is List ? ctx.props['options'] as List : const []))
        if (o is Map && o.containsKey('value'))
          (valor: '${o['value']}', rotulo: o['label'] is String ? o['label'] as String : '${o['value']}'),
    ];

/// O rótulo do controle: `label` (texto ou por idioma) ou o nome da variável.
String? rotuloDoControle(ContextoDoWidget ctx) =>
    ctx.texto('label') ?? (ctx.props['variable'] is String ? ctx.props['variable'] as String : null);

Widget _envolver(Widget filho) =>
    Padding(padding: const EdgeInsets.all(8), child: Center(child: filho));

InputDecoration _decoracao(String? rotulo) =>
    InputDecoration(labelText: rotulo, isDense: true, border: const OutlineInputBorder());

Widget _lista(ContextoDoWidget ctx, List<OpcaoDeFiltro> opcoes, String? escolhido, void Function(String?) mudar,
        {bool limpar = true}) =>
    DropdownButtonFormField<String>(
      key: ValueKey('control-${ctx.widget.id}-$escolhido'),
      initialValue: escolhido != null && opcoes.any((o) => o.valor == escolhido) ? escolhido : null,
      isExpanded: true,
      isDense: true,
      decoration: _decoracao(rotuloDoControle(ctx)),
      items: [
        if (limpar && escolhido != null) DropdownMenuItem(value: '', child: Text(ctx.traducao('filtro.todos'))),
        for (final o in opcoes) DropdownMenuItem(value: o.valor, child: Text(o.rotulo, overflow: TextOverflow.ellipsis)),
      ],
      onChanged: (x) => mudar(x == null || x.isEmpty ? null : x),
    );

// ── select ───────────────────────────────────────────────────────────────────

Widget _select(BuildContext context, ContextoDoWidget ctx) {
  final opcoes = opcoesDoControle(ctx);
  final valor = ctx.props['value'];
  if (ctx.props['multiple'] == true) {
    final sel = valor is List ? valor.map((e) => '$e').toSet() : <String>{};
    final rotulo = rotuloDoControle(ctx);
    final texto = sel.isEmpty
        ? ctx.traducao('filtro.todos')
        : opcoes.where((o) => sel.contains(o.valor)).map((o) => o.rotulo).join(', ');
    return _envolver(InkWell(
      key: ValueKey('control-${ctx.widget.id}'),
      onTap: () async {
        final novo = await showDialog<Set<String>>(
          context: context,
          builder: (_) => EscolhaMultipla(titulo: rotulo ?? '', opcoes: opcoes, escolhidos: sel),
        );
        if (novo != null) ctx.emitir('change', [for (final o in opcoes) if (novo.contains(o.valor)) o.valor]);
      },
      child: InputDecorator(decoration: _decoracao(rotulo), child: Text(texto, maxLines: 1, overflow: TextOverflow.ellipsis)),
    ));
  }
  return _envolver(_lista(ctx, opcoes, valor == null ? null : '$valor', (x) => ctx.emitir('change', x)));
}

// ── date-range ───────────────────────────────────────────────────────────────

Widget _periodo(BuildContext context, ContextoDoWidget ctx) {
  final opcoes = opcoesDePeriodo(clock.now(), ctx.idioma, ctx.traducao);
  final valor = ctx.props['value'];
  final escolhido = valor is String && opcoes.any((o) => o.valor == valor) ? valor : null;
  return _envolver(_lista(ctx, opcoes, escolhido, (x) {
    if (x != null) ctx.emitir('change', x);
  }, limpar: false));
}

// ── search ───────────────────────────────────────────────────────────────────

class _Busca extends StatefulWidget {
  const _Busca(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Busca> createState() => _BuscaState();
}

/// Grava 300 ms depois da última tecla; texto vazio limpa a variável.
class _BuscaState extends State<_Busca> {
  late final _texto = TextEditingController(text: _externo);
  Timer? _espera;

  String get _externo => widget.ctx.props['value'] is String ? widget.ctx.props['value'] as String : '';

  @override
  void didUpdateWidget(_Busca antigo) {
    super.didUpdateWidget(antigo);
    // Valor que mudou fora (outro controle, o app): mostra, salvo enquanto a pessoa digita.
    if (_espera == null && _externo != _texto.text) _texto.text = _externo;
  }

  @override
  void dispose() {
    _espera?.cancel();
    _texto.dispose();
    super.dispose();
  }

  void _mudou(String v) {
    _espera?.cancel();
    _espera = Timer(esperaDaBusca, () {
      _espera = null;
      widget.ctx.emitir('change', v.isEmpty ? null : v);
    });
  }

  @override
  Widget build(BuildContext context) => _envolver(TextField(
        key: ValueKey('control-${widget.ctx.widget.id}'),
        controller: _texto,
        textInputAction: TextInputAction.search,
        decoration: _decoracao(rotuloDoControle(widget.ctx)).copyWith(
          hintText: widget.ctx.texto('placeholder'),
          prefixIcon: const Icon(Icons.search, size: 18),
        ),
        onChanged: _mudou,
      ));
}

Widget _busca(BuildContext context, ContextoDoWidget ctx) => _Busca(ctx);

// ── button ───────────────────────────────────────────────────────────────────

/// Com variável, grava o valor fixo; sem, só emite `click` para o blueprint.
Widget _botao(BuildContext context, ContextoDoWidget ctx) => _envolver(FilledButton(
      key: ValueKey('control-${ctx.widget.id}'),
      onPressed: () =>
          ctx.props['variable'] is String ? ctx.emitir('change', ctx.props['value']) : ctx.emitir('click', null),
      child: Text(rotuloDoControle(ctx) ?? ''),
    ));

// ── switch ───────────────────────────────────────────────────────────────────

Widget _chave(BuildContext context, ContextoDoWidget ctx) => _envolver(SwitchListTile(
      key: ValueKey('control-${ctx.widget.id}'),
      dense: true,
      contentPadding: EdgeInsets.zero,
      title: Text(rotuloDoControle(ctx) ?? ''),
      value: ctx.props['value'] == true,
      onChanged: (x) => ctx.emitir('change', x),
    ));

const _categoria = 'control';

/// Os controles com versão nativa.
const controles = [
  DefinicaoDeWidget(tipo: 'select', usaDados: false, categoria: _categoria, construir: _select),
  DefinicaoDeWidget(tipo: 'date-range', usaDados: false, categoria: _categoria, construir: _periodo),
  DefinicaoDeWidget(tipo: 'search', usaDados: false, categoria: _categoria, construir: _busca),
  DefinicaoDeWidget(tipo: 'button', usaDados: false, categoria: _categoria, construir: _botao),
  DefinicaoDeWidget(tipo: 'switch', usaDados: false, categoria: _categoria, construir: _chave),
];
