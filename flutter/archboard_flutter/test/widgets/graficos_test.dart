import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/contrato.dart';
import 'package:archboard_flutter/src/widgets/graficos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Gráficos (tarefa 3.2): a tabulação, a legenda e os formatos do web, e cada tipo desenhando sem erro.
void main() {
  const linhas = [
    {'mes': 'jan', 'regiao': 'Sul', 'valor': 10, 'meta': 20},
    {'mes': 'jan', 'regiao': 'Norte', 'valor': 30, 'meta': 20},
    {'mes': 'fev', 'regiao': 'Sul', 'valor': 5, 'meta': 10},
  ];

  group('parte pura', () {
    test('categorias na ordem das linhas, somando repetidas; uma série por campo', () {
      final t = tabular(linhas, 'mes', ['valor', 'meta']);
      expect(t.categorias, ['jan', 'fev']);
      expect(t.series.map((s) => s.nome), ['valor', 'meta']);
      expect(t.series.first.valores, [40, 5]);
    });

    test('com a dimensão de série, uma série por valor; lacuna é nula', () {
      final t = tabular(linhas, 'mes', ['valor'], 'regiao');
      expect(t.series.map((s) => s.nome), ['Sul', 'Norte']);
      expect(t.series[1].valores, [30, null]);
    });

    test('empilhado 100%: cada série em percentual do total da categoria', () {
      final p = emPercentual(tabular(linhas, 'mes', ['valor'], 'regiao'));
      expect(p[0].valores, [25, 100]);
      expect(p[1].valores, [75, null]);
    });

    test('legenda automática só com mais de um item', () {
      expect(mostrarLegenda(null, 1), isFalse);
      expect(mostrarLegenda('auto', 2), isTrue);
      expect(mostrarLegenda('true', 1), isTrue);
      expect(mostrarLegenda(false, 5), isFalse);
    });
  });

  const dados = DataResponse(
    fields: [
      DataField(field: 'mes'),
      DataField(field: 'regiao'),
      DataField(field: 'valor', unit: 'BRL'),
      DataField(field: 'meta', unit: 'BRL'),
    ],
    rows: linhas,
  );

  ContextoDoWidget ctx(String tipo, Map<String, String> ligacao, [Map<String, Object?> props = const {}]) {
    final w = DashboardWidget.fromJson({
      'id': 'g',
      'type': tipo,
      'typeVersion': 1,
      'placement': {
        'grid': {
          'lg': {'x': 0, 'y': 0, 'w': 12, 'h': 12},
        },
      },
      'props': props,
      'data': {'dataset': 'd', 'mapping': ligacao},
    });
    return ContextoDoWidget(
      widget: w,
      dados: dados,
      papeis: resolverPapeis(widgetsNativos.de(tipo)!.papeis, ligacao, dados),
      traducao: Traducao('pt-BR'),
      idioma: 'pt-BR',
    );
  }

  test('formatos: valor como no widget, eixo compacto', () {
    final c = ctx('column', {'category': 'mes', 'value': 'valor'}, {'format': 'currency'});
    final f = FormatosDoGrafico(c, 'BRL');
    expect(f.valor(1500), 'R\$ 1.500,00');
    expect(f.eixo(1500), startsWith('R\$'));
    expect(FormatosDoGrafico(c, 'BRL', percentual: true).eixo(50), '50%');
  });

  test('resumo: título, itens, maior e menor', () {
    final c = ctx('column', {'category': 'mes', 'value': 'valor'}, {'title': 'Vendas', 'format': 'integer'});
    expect(resumoDoGrafico(c, 'column', [40, 5], FormatosDoGrafico(c, null), 2), 'Vendas: 2 itens; maior valor 40, menor 5.');
    final semTitulo = ctx('pie', {'category': 'regiao', 'value': 'valor'});
    expect(resumoDoGrafico(semTitulo, 'pie', [], FormatosDoGrafico(semTitulo, null), 0), startsWith('Pizza: 0 itens'));
  });

  final casos = <String, Map<String, String>>{
    'line': {'category': 'mes', 'value': 'valor'},
    'area': {'category': 'mes', 'value': 'valor', 'series': 'regiao'},
    'column': {'category': 'mes', 'value': 'valor'},
    'bar': {'category': 'mes', 'value': 'valor', 'target': 'meta'},
    'stacked': {'category': 'mes', 'value': 'valor', 'series': 'regiao'},
    'grouped': {'category': 'mes', 'value': 'valor,meta'},
    'pie': {'category': 'regiao', 'value': 'valor'},
    'donut': {'category': 'regiao', 'value': 'valor'},
    'radar': {'category': 'regiao', 'value': 'valor'},
    'scatter': {'x': 'meta', 'y': 'valor', 'series': 'regiao'},
    'funnel': {'category': 'regiao', 'value': 'valor'},
    'combo': {'category': 'mes', 'value': 'valor', 'line': 'meta'},
  };

  for (final e in casos.entries) {
    testWidgets('${e.key} desenha, com o resumo para leitor de tela', (tester) async {
      final c = ctx(e.key, e.value, {'title': 'Vendas', 'secondaryAxis': true});
      await tester.pumpWidget(MaterialApp(
        home: Scaffold(
          body: SizedBox(
            width: 480,
            height: 300,
            child: Builder(
              builder: (context) => TemaDoPainelEscopo(
                tema: TemaDoPainel.resolver(null, Theme.of(context)),
                child: Builder(builder: (context) => widgetsNativos.de(e.key)!.construir(context, c)),
              ),
            ),
          ),
        ),
      ));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.text('Vendas'), findsOneWidget);
      expect(find.bySemanticsLabel(RegExp('^Vendas')), findsOneWidget);
    });
  }

  test('eixo de valores: faixa com ou sem zero e intervalo redondo para umas cinco divisões', () {
    expect(faixaDoEixo([20000, 39000], comZero: false), (min: 20000.0, max: 39000.0));
    expect(faixaDoEixo([20000, 39000]), (min: 0.0, max: 39000.0));
    expect(faixaDoEixo([-5, 10]), (min: -5.0, max: 10.0));
    expect(intervaloDoEixo((min: 20000, max: 39000)), 5000);
    expect(intervaloDoEixo((min: 0, max: 39000)), 10000);
    expect(intervaloDoEixo((min: 0, max: 100)), 20);
    expect(intervaloDoEixo((min: 0, max: 12)), 2.5);
    expect(intervaloDoEixo((min: 0, max: 0)), isNull);
  });
}
