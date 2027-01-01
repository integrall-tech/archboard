import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/contrato.dart';
import 'package:archboard_flutter/src/widgets/indicadores.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Indicadores (tarefa 3.1): contador, medidor e anel, com as contas do web.
void main() {
  ContextoDoWidget ctx(
    String tipo,
    Map<String, Object?> props,
    DataResponse dados, {
    Map<String, String>? ligacao,
    String idioma = 'pt-BR',
  }) {
    final w = DashboardWidget.fromJson({
      'id': 'w',
      'type': tipo,
      'typeVersion': 1,
      'placement': {
        'grid': {
          'lg': {'x': 0, 'y': 0, 'w': 6, 'h': 6},
        },
      },
      'props': props,
      'data': {'dataset': 'd', 'mapping': ?ligacao},
    });
    final def = widgetsNativos.de(tipo)!;
    return ContextoDoWidget(
      widget: w,
      dados: dados,
      papeis: resolverPapeis(def.papeis, ligacao, dados),
      traducao: Traducao(idioma),
      idioma: idioma,
    );
  }

  const vendas = DataResponse(
    fields: [
      DataField(field: 'valor', unit: 'BRL'),
      DataField(field: 'meta', unit: 'BRL'),
    ],
    rows: [
      {'valor': 600, 'meta': 1000},
      {'valor': 300, 'meta': 500},
    ],
  );

  group('contador', () {
    test('soma do papel value, inteiro por padrão e o formato pedido', () {
      expect(textoDoContador(ctx('counter', {}, vendas, ligacao: {'value': 'valor'})).texto, '900');
      expect(
        textoDoContador(ctx('counter', {'format': 'currency'}, vendas, ligacao: {'value': 'valor'})).texto,
        'R\$ 900,00',
      );
      expect(textoDoContador(ctx('counter', {'aggregate': 'first'}, vendas, ligacao: {'value': 'valor'})).valor, 600);
    });

    testWidgets('mostra o valor final para o leitor de tela', (tester) async {
      await tester.pumpWidget(_montar(ctx('counter', {'title': 'Pedidos'}, vendas, ligacao: {'value': 'valor'})));
      await tester.pumpAndSettle();
      expect(find.text('900'), findsOneWidget);
      expect(find.text('Pedidos'), findsOneWidget);
      expect(find.bySemanticsLabel('900'), findsOneWidget);
    });
  });

  group('medidor e anel', () {
    test('percentual sobre a meta, e o texto da meta', () {
      final l = leituraDoProgresso(
        ctx('gauge', {'format': 'currency'}, vendas, ligacao: {'value': 'valor', 'target': 'meta'}),
      );
      expect(l.percentual, 60);
      expect(l.textoDoPercentual, '60%');
      expect(l.textoDaMeta, 'da meta de R\$ 1.500,00');
    });

    test('sem meta, sobre o max (padrão 100); max zero não dá número', () {
      const um = DataResponse(
        fields: [DataField(field: 'valor')],
        rows: [
          {'valor': 42},
        ],
      );
      expect(leituraDoProgresso(ctx('ring-progress', {}, um, ligacao: {'value': 'valor'})).percentual, 42);
      expect(leituraDoProgresso(ctx('ring-progress', {'max': 200}, um, ligacao: {'value': 'valor'})).percentual, 21);
      final zero = leituraDoProgresso(ctx('ring-progress', {'max': 0}, um, ligacao: {'value': 'valor'}));
      expect(zero.percentual, isNull);
      expect(zero.textoDaMeta, isNull);
    });

    for (final tipo in ['gauge', 'ring-progress']) {
      testWidgets('$tipo desenha o percentual e a meta', (tester) async {
        await tester.pumpWidget(
          _montar(ctx(tipo, {'title': 'Meta'}, vendas, ligacao: {'value': 'valor', 'target': 'meta'}, idioma: 'en-US')),
        );
        await tester.pumpAndSettle();
        expect(find.text('60%'), findsOneWidget);
        expect(find.text('of the 1,500 target'), findsOneWidget);
        expect(find.bySemanticsLabel('60%, of the 1,500 target'), findsOneWidget);
        expect(tester.takeException(), isNull);
      });
    }
  });

  group('barra de meta', () {
    const papeis = {'value': 'realizado', 'target': 'meta', 'expected': 'esperado'};
    DataResponse linha(Map<String, Object?> r) =>
        DataResponse(fields: [for (final c in r.keys) DataField(field: c)], rows: [r]);

    test('realizado e esperado sobre a meta', () {
      final l = leituraDaBarraDeMeta(
        ctx('goal-bar', {}, linha({'realizado': 58, 'meta': 100, 'esperado': 62}), ligacao: papeis),
      );
      expect((l.percentual, l.esperado), (58, 62));
      expect((l.textoDoPercentual, l.textoDoEsperado, l.textoDaMeta), ('58%', 'esperado 62%', 'da meta de 100'));
    });

    test('sem esperado não há texto dele; sem realizado ou com meta zero, travessão e não 0%', () {
      final sem = leituraDaBarraDeMeta(ctx('goal-bar', {}, linha({'realizado': 120, 'meta': 100}), ligacao: papeis));
      expect((sem.textoDoPercentual, sem.esperado, sem.textoDoEsperado), ('120%', null, null));
      for (final r in [
        {'realizado': null, 'meta': 100},
        {'realizado': 58, 'meta': 0},
      ]) {
        expect(leituraDaBarraDeMeta(ctx('goal-bar', {}, linha(r), ligacao: papeis)).textoDoPercentual, '—');
      }
    });

    testWidgets('desenha os textos, com o nome para o leitor de tela', (tester) async {
      await tester.pumpWidget(
        _montar(ctx('goal-bar', {}, linha({'realizado': 58, 'meta': 100, 'esperado': 62}), ligacao: papeis)),
      );
      expect(find.text('58%'), findsOneWidget);
      expect(find.text('esperado 62%'), findsOneWidget);
      expect(find.bySemanticsLabel('58%, da meta de 100, esperado 62%'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });
}

Widget _montar(ContextoDoWidget ctx) {
  final material = ThemeData(brightness: Brightness.light);
  return MaterialApp(
    theme: material,
    home: Scaffold(
      body: SizedBox(
        width: 320,
        height: 240,
        child: Builder(
          builder: (context) => TemaDoPainelEscopo(
            tema: TemaDoPainel.resolver(null, Theme.of(context)),
            child: Builder(builder: (context) => widgetsNativos.de(ctx.widget.type)!.construir(context, ctx)),
          ),
        ),
      ),
    ),
  );
}
