import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/contrato.dart';
import 'package:archboard_flutter/src/widgets/tabelas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Tabela de dados e ranking (tarefa 3.3), com as regras do web.
void main() {
  const vendas = DataResponse(
    fields: [DataField(field: 'vendedor'), DataField(field: 'valor', unit: 'BRL')],
    rows: [
      {'vendedor': 'Ana', 'valor': 100},
      {'vendedor': 'Bia', 'valor': 300},
      {'vendedor': 'Ana', 'valor': 250},
      {'vendedor': 'Caio', 'valor': null},
      {'vendedor': 'Davi', 'valor': 50},
    ],
  );

  ContextoDoWidget ctx(String tipo, Map<String, Object?> props, [Map<String, String>? ligacao]) {
    final w = DashboardWidget.fromJson({
      'id': 't',
      'type': tipo,
      'typeVersion': 1,
      'placement': {
        'grid': {
          'lg': {'x': 0, 'y': 0, 'w': 12, 'h': 12},
        },
      },
      'props': props,
      'data': {'dataset': 'd', 'mapping': ?ligacao},
    });
    return ContextoDoWidget(
      widget: w,
      dados: vendas,
      papeis: resolverPapeis(widgetsNativos.de(tipo)!.papeis, ligacao, vendas),
      traducao: Traducao('pt-BR'),
      idioma: 'pt-BR',
    );
  }

  Future<void> montar(WidgetTester tester, ContextoDoWidget c) async {
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: SizedBox(
          width: 480,
          height: 360,
          child: Builder(
            builder: (context) => TemaDoPainelEscopo(
              tema: TemaDoPainel.resolver(null, Theme.of(context)),
              child: Builder(builder: (context) => widgetsNativos.de(c.widget.type)!.construir(context, c)),
            ),
          ),
        ),
      ),
    ));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  }

  group('ranking', () {
    test('soma por categoria, do maior para o menor, sem linha sem número, até o limite', () {
      final itens = itensDoRanking(vendas.rows, 'vendedor', 'valor', 10);
      expect(itens.map((i) => i.nome), ['Ana', 'Bia', 'Davi']);
      expect(itens.first.valor, 350);
      expect(itensDoRanking(vendas.rows, 'vendedor', 'valor', 0).length, 1);
      expect(itensDoRanking(vendas.rows, null, 'valor', 10), isEmpty);
    });

    testWidgets('posição, nome e valor no formato pedido', (tester) async {
      await montar(tester, ctx('ranking', {'format': 'currency', 'limit': 2}, {'category': 'vendedor', 'value': 'valor'}));
      expect(find.text('Ana'), findsOneWidget);
      expect(find.text('Davi'), findsNothing);
      expect(find.text('R\$ 350,00'), findsOneWidget);
      expect(find.text('2'), findsOneWidget);
    });

    test('na ordem recebida: não soma, não ordena, e a posição é a do campo ou a da linha', () {
      const linhas = <Map<String, dynamic>>[
        {'lugar': 1, 'nome': 'Ana', 'ritmo': 98},
        {'lugar': 1, 'nome': 'Ana', 'ritmo': 104},
        {'lugar': null, 'nome': 'Média da equipe', 'ritmo': null},
      ];
      expect(linhasRecebidas(linhas, 'nome', 'ritmo', 'lugar', 10), [
        (posicao: 1, nome: 'Ana', valor: 98),
        (posicao: 1, nome: 'Ana', valor: 104),
        (posicao: null, nome: 'Média da equipe', valor: null),
      ]);
      expect(linhasRecebidas(linhas, 'nome', 'ritmo', null, 2).map((l) => l.posicao), [1, 2]);
    });

    testWidgets('na ordem recebida, a linha sem valor aparece com travessão', (tester) async {
      await montar(tester, ctx('ranking', {'asReceived': true}, {'category': 'vendedor', 'value': 'valor'}));
      expect(find.text('Ana'), findsNWidgets(2));
      expect(find.text('—'), findsOneWidget);
      expect(find.text('5'), findsOneWidget);
    });
  });

  group('tabela de dados', () {
    test('célula: número formatado, texto numérico só com formato, nulo vazio', () {
      expect(textoDaCelula(1234.5, idioma: 'pt-BR'), '1.234,5');
      expect(textoDaCelula('12', idioma: 'pt-BR'), '12');
      expect(textoDaCelula('12', formato: 'integer', idioma: 'pt-BR'), '12');
      expect(textoDaCelula(true, idioma: 'pt-BR'), 'true');
      // Datas pelo tipo do campo, no fuso do aparelho (spec widgets, "Datas nas tabelas").
      final saida = DateTime(2026, 12, 13, 16, 17, 47).toUtc().toIso8601String();
      expect(textoDaCelula(saida, tipo: 'datetime', idioma: 'pt-BR'), '13/12/2026, 16:17');
      expect(textoDaCelula('2026-12-13', tipo: 'date', idioma: 'pt-BR'), '13/12/2026');
      expect(textoDaCelula('2026-12-13', tipo: 'string', idioma: 'pt-BR'), '2026-12-13');
      expect(textoDaCelula('2026-02-31', tipo: 'date', idioma: 'pt-BR'), '2026-02-31');
      expect(textoDaCelula('ontem', tipo: 'datetime', idioma: 'pt-BR'), 'ontem');
      expect(textoDaCelula(null, idioma: 'pt-BR'), '');
    });

    test('ordenação numérica e por texto, estável', () {
      final porValor = ordenarLinhas(vendas.rows, 'valor', crescente: false);
      expect(porValor.map((r) => r['valor']).take(3), [300, 250, 100]);
      final porNome = ordenarLinhas(vendas.rows, 'vendedor', crescente: true);
      expect(porNome.map((r) => r['vendedor']), ['Ana', 'Ana', 'Bia', 'Caio', 'Davi']);
      expect(porNome.first['valor'], 100);
    });

    test('colunas pedidas, com rótulo no idioma; sem elas, os campos da resposta', () {
      final pedidas = colunasDaTabela(ctx('data-table', {
        'columns': [
          {
            'field': 'valor',
            'label': {'pt-BR': 'Valor', 'en-US': 'Amount'},
            'format': 'currency',
          },
        ],
      }));
      expect(pedidas.single.rotulo, 'Valor');
      expect(pedidas.single.formato, 'currency');
      expect(colunasDaTabela(ctx('data-table', {})).map((c) => c.campo), ['vendedor', 'valor']);
    });

    testWidgets('ordena pelo cabeçalho e pagina', (tester) async {
      await montar(tester, ctx('data-table', {'pageSize': 2}));
      expect(find.text('5 linhas'), findsOneWidget);
      expect(find.text('Bia'), findsOneWidget);
      expect(find.text('Davi'), findsNothing);
      await tester.tap(find.text('valor'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('valor ▲'));
      await tester.pumpAndSettle();
      expect(find.text('valor ▼'), findsOneWidget);
      expect(find.text('300'), findsOneWidget);
      await tester.tap(find.byTooltip('Próxima página'));
      await tester.pumpAndSettle();
      expect(find.text('Página 2'), findsOneWidget);
      expect(find.text('100'), findsOneWidget);
    });
  });
}
