/// Indicadores (tarefa 3.1), com as regras do web: valor agregado, variação sobre a comparação e cor pelo sentido bom.
library;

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
