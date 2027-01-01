// Teste de imagem de cada widget nativo nos dois temas (tarefa 7.1), com os dados falsos do protótipo
// (`prototype/fixtures.json`), como o teste visual do web (`e2e/visual`). Hora fixa e animações desligadas.
//
// As referências (`goldens/`) são do Linux: o teste só roda no Linux, como o job "Visualizador Flutter" do CI. Para
// gerar ou atualizar, num Mac ou no Linux: `sh tool/visual_docker.sh --update-goldens`. A fonte é a Roboto do
// Flutter SDK, para o texto aparecer de verdade. Para só ver as imagens fora do Linux, com ARCHBOARD_VISUAL=1 (as
// referências do Linux não batem com as de outro sistema).
@Tags(['visual'])
library;

import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/widgets/mapa.dart' show recorteDasUfs;
import 'package:clock/clock.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Uma amostra: props, ligação, campos e linhas; e o tamanho da célula.
typedef Amostra = ({
  Map<String, Object?> props,
  Map<String, String>? mapping,
  List<Map<String, Object?>> fields,
  List<Map<String, Object?>> rows,
  Size tamanho,
});

const _cartao = Size(400, 260);
const _alto = Size(400, 400);

Amostra _a(Map<String, Object?> props,
        {Map<String, String>? mapping,
        List<Map<String, Object?>> fields = const [],
        List<Map<String, Object?>> rows = const [],
        Size tamanho = _cartao}) =>
    (props: props, mapping: mapping, fields: fields, rows: rows, tamanho: tamanho);

/// As amostras, as mesmas do `amostras.ts` do web sempre que o tipo tem versão nativa.
Map<String, Amostra> amostras(Map<String, dynamic> fx) {
  List<Map<String, Object?>> brl(List<String> campos) => [for (final c in campos) {'field': c, 'unit': 'BRL'}];
  List<Map<String, Object?>> linhas(String chave) => [for (final r in fx[chave] as List) Map<String, Object?>.from(r as Map)];
  final k = fx['kpis'] as Map<String, dynamic>;
  final metas = (fields: [{'field': 'supervisor'}, ...brl(['realizado', 'meta'])], rows: linhas('metas'));
  final porDia = (fields: [{'field': 'dia'}, ...brl(['valor'])], rows: linhas('porDia'));
  final porFamilia = (fields: [{'field': 'familia'}, ...brl(['valor'])], rows: linhas('porFamilia'));
  final ranking = (fields: [{'field': 'vendedor'}, ...brl(['total'])], rows: linhas('ranking'));
  const moeda = {'format': 'currency', 'decimals': 0};
  final faturamento = (k['faturamento'] as Map)['valor'] as num;
  final filiais = [
    for (final f in fx['filiais'] as List) {'value': (f as Map)['id'], 'label': f['nome']},
  ];

  Amostra grafico(String titulo, Map<String, String> mapping, ({List<Map<String, Object?>> fields, List<Map<String, Object?>> rows}) d,
          [Map<String, Object?> extra = const {}]) =>
      _a({'title': titulo, ...moeda, ...extra}, mapping: mapping, fields: d.fields, rows: d.rows, tamanho: const Size(480, 300));

  return {
    'kpi-card': _a({'title': 'Faturamento', ...moeda, 'compareLabel': 'vs. outubro'},
        mapping: {'value': 'total', 'compare': 'anterior'},
        fields: brl(['total', 'anterior']),
        rows: [
          {'total': faturamento, 'anterior': faturamento / 1.084},
        ]),
    'counter': _a({'title': 'Pedidos hoje'}, mapping: {'value': 'pedidos'}, fields: [
      {'field': 'pedidos'},
    ], rows: [
      {'pedidos': (k['pedidos'] as Map)['valor']},
    ]),
    'gauge': _a({'title': 'Meta do mês', ...moeda},
        mapping: {'value': 'realizado', 'target': 'meta'}, fields: metas.fields, rows: metas.rows, tamanho: _alto),
    'ring-progress': _a({'title': 'Meta do mês', ...moeda},
        mapping: {'value': 'realizado', 'target': 'meta'}, fields: metas.fields, rows: metas.rows, tamanho: _alto),
    'goal-bar': _a({'title': 'Meta e esperado até hoje', ...moeda},
        mapping: {'value': 'realizado', 'target': 'meta', 'expected': 'esperado'},
        fields: brl(['realizado', 'meta', 'esperado']),
        rows: [Map<String, Object?>.from(fx['metaComEsperado'] as Map)]),
    'line': grafico('Faturamento por dia', {'category': 'dia', 'value': 'valor'}, porDia),
    'area': grafico('Faturamento por dia', {'category': 'dia', 'value': 'valor'}, porDia, {'smooth': true}),
    'column': grafico('Vendas por família', {'category': 'familia', 'value': 'valor'}, porFamilia),
    'bar': grafico('Meta por supervisor', {'category': 'supervisor', 'value': 'realizado', 'target': 'meta'}, metas),
    'stacked': grafico('Realizado e meta', {'category': 'supervisor', 'value': 'realizado,meta'}, metas),
    'grouped': grafico('Realizado e meta', {'category': 'supervisor', 'value': 'realizado,meta'}, metas),
    'pie': grafico('Vendas por família', {'category': 'familia', 'value': 'valor'}, porFamilia, {'legend': 'false'}),
    'donut': grafico('Vendas por família', {'category': 'familia', 'value': 'valor'}, porFamilia, {'legend': 'false'}),
    'radar': grafico('Realizado e meta', {'category': 'supervisor', 'value': 'realizado,meta'}, metas),
    'scatter': grafico('Meta × realizado', {'x': 'meta', 'y': 'realizado', 'series': 'supervisor'}, metas),
    'funnel': grafico('Vendas por família', {'category': 'familia', 'value': 'valor'}, porFamilia),
    'combo': grafico('Realizado e meta', {'category': 'supervisor', 'value': 'realizado', 'line': 'meta'}, metas),
    'data-table': _a({
      'title': 'Vendedores',
      'pageSize': 5,
      'columns': [
        {'field': 'vendedor', 'label': 'Vendedor'},
        {'field': 'total', 'label': 'Total', 'format': 'currency'},
      ],
    }, fields: ranking.fields, rows: ranking.rows, tamanho: const Size(480, 320)),
    'ranking': _a({'title': 'Ranking de vendedores', 'format': 'compact', 'decimals': 0},
        mapping: {'category': 'vendedor', 'value': 'total'}, fields: ranking.fields, rows: ranking.rows, tamanho: const Size(480, 320)),
    'rich-text': _a({
      'title': 'Avisos',
      'content': '### Metas de novembro\nVendas **acima** da _meta_ em duas equipes.\n\n- Norte: 86%\n- Sul: 95%\n\n'
          'Veja [o manual](https://exemplo.com.br/manual).',
    }, tamanho: const Size(400, 300)),
    'date-time': _a({'display': 'datetime'}),
    // Sem arquivo: o estado vazio, sem rede.
    'image': _a({'alt': 'Amostra', 'fit': 'contain'}),
    'marquee': _a({'text': 'Promoção de bebidas até sexta · Frios com 10% de desconto'}, tamanho: const Size(480, 80)),
    'panel-title': _a({'title': 'Distribuidora Aurora · vendas ao vivo', 'subtitle': 'Novembro de 2026', 'clock': true},
        tamanho: const Size(800, 100)),
    'frame': _a({'title': 'Equipe Norte', 'borderColor': '#1c7ed6', 'borderWidth': 2, 'radius': 12}),
    'backdrop': _a({
      'fill': {
        'type': 'linear',
        'angle': 135,
        'stops': ['#0b1d2a', '#081318'],
      },
      'opacity': 1,
    }),
    'select': _a({'label': 'Filial', 'value': 'mga', 'options': filiais}, tamanho: const Size(320, 90)),
    'date-range': _a({'label': 'Período', 'value': 'thisMonth'}, tamanho: const Size(320, 90)),
    'search': _a({'label': 'Vendedor', 'value': 'Ana', 'placeholder': 'Nome do vendedor'}, tamanho: const Size(320, 90)),
    'button': _a({'label': 'Só Maringá', 'value': 'mga'}, tamanho: const Size(320, 90)),
    'switch': _a({'label': 'Só clientes ativos', 'value': true}, tamanho: const Size(320, 90)),
    'container': _a({'title': 'Detalhe do mês'}),
    'group': _a({}),
    'tabs': _a({
      'tabs': [
        {'key': 'vendas', 'label': 'Vendas'},
        {'key': 'metas', 'label': 'Metas'},
      ],
      'defaultTab': 'vendas',
    }),
    'carousel': _a({
      'pages': [
        {'key': 'p1'},
        {'key': 'p2'},
        {'key': 'p3'},
      ],
      'intervalSeconds': 8,
    }),
    'choropleth-br': _a({'title': 'Vendas por UF', ...moeda},
        mapping: {'region': 'uf', 'value': 'total'},
        fields: [{'field': 'uf'}, ...brl(['total'])],
        rows: const [
          {'uf': 'PR', 'total': 744894},
          {'uf': 'SC', 'total': 213000},
          {'uf': 'SP', 'total': 180400},
          {'uf': 'RS', 'total': 98000},
          {'uf': 'MS', 'total': 48000},
        ],
        tamanho: const Size(400, 420)),
  };
}

Future<void> _fonte(String familia, List<String> arquivos) async {
  final pasta = '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/material_fonts';
  final loader = FontLoader(familia);
  for (final a in arquivos) {
    loader.addFont(File('$pasta/$a').readAsBytes().then((b) => ByteData.view(b.buffer)));
  }
  await loader.load();
}

/// A hora das amostras, a mesma do teste visual do web.
final horaFixa = DateTime(2026, 11, 29, 14, 5);

void main() {
  final fx = jsonDecode(File('../../prototype/fixtures.json').readAsStringSync()) as Map<String, dynamic>;
  final todas = amostras(fx);

  setUpAll(() async {
    await _fonte('Roboto', ['Roboto-Regular.ttf', 'Roboto-Medium.ttf', 'Roboto-Bold.ttf']);
    await _fonte('MaterialIcons', ['MaterialIcons-Regular.otf']);
  });

  test('há amostra para cada widget nativo', () {
    expect(todas.keys.toSet(), widgetsNativos.tipos.toSet());
  });

  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  for (final tema in ['light', 'dark']) {
    for (final MapEntry(key: tipo, value: a) in todas.entries) {
      testWidgets('$tipo, tema $tema', (tester) async {
        await tester.runAsync(recorteDasUfs);
        final api = ArchBoardApi(
          baseUrl: 'https://erp.exemplo/api',
          token: ({bool renovar = false}) async => 'tk',
          httpClient: MockClient((r) async {
            if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
            if (r.url.path.contains('/releases')) {
              return json({
                'id': 'r1',
                'dashboardId': 'd1',
                'number': 1,
                'datasets': ['amostra'],
                'document': {
                  'schemaVersion': 1,
                  'name': 'Amostra',
                  'theme': {'scheme': tema},
                  // Grade de linhas de 10 px, sem espaço: a célula ocupa a tela toda, em qualquer breakpoint.
                  'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 10, 'gap': 0},
                  'widgets': [
                    {
                      'id': 'w',
                      'type': tipo,
                      'typeVersion': 1,
                      'placement': {
                        for (final bp in ['xs', 'sm', 'md', 'lg']) bp: {'x': 0, 'y': 0, 'w': 24, 'h': a.tamanho.height ~/ 10},
                      },
                      'props': a.props,
                      if (a.rows.isNotEmpty) 'data': {'dataset': 'amostra', 'mapping': ?a.mapping},
                    },
                  ],
                },
              });
            }
            return json({'fields': a.fields, 'rows': a.rows});
          }),
        );
        tester.view.physicalSize = a.tamanho;
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        await withClock(Clock.fixed(horaFixa), () async {
          await tester.pumpWidget(MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: ThemeData(fontFamily: 'Roboto'),
            // Movimento reduzido: o letreiro e o carrossel ficam parados.
            builder: (context, filho) =>
                MediaQuery(data: MediaQuery.of(context).copyWith(disableAnimations: true), child: filho!),
            home: Scaffold(body: ArchBoardViewer(api: api, releaseId: 'r1')),
          ));
          for (var i = 0; i < 10; i++) {
            await tester.pump(const Duration(milliseconds: 100));
          }
        });
        await expectLater(find.byType(ArchBoardViewer), matchesGoldenFile('goldens/$tipo-$tema.png'));
      }, skip: !Platform.isLinux && Platform.environment['ARCHBOARD_VISUAL'] == null);
    }
  }
}
