import 'dart:convert';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// Conteúdo, controles e estrutura no visualizador (tarefa 3.4): filhos nas abas, no grupo, no carrossel e no canvas;
/// controles gravando as variáveis; texto rico, imagem, letreiro.
void main() {
  http.Response json(Object corpo) =>
      http.Response.bytes(utf8.encode(jsonEncode(corpo)), 200, headers: {'content-type': 'application/json'});

  Map<String, Object?> lg(int x, int y, int w, int h) => {
        'lg': {'x': x, 'y': y, 'w': w, 'h': h},
      };

  Map<String, Object?> w(String id, String tipo, Map<String, Object?> placement,
          {Map<String, Object?>? props, Map<String, Object?>? parent, Map<String, Object?>? data, bool? popupOnly}) =>
      {
        'id': id,
        'type': tipo,
        'typeVersion': 1,
        'placement': placement,
        'props': ?props,
        'parent': ?parent,
        'data': ?data,
        'popupOnly': ?popupOnly,
      };

  Map<String, Object?> kpi(String id, String titulo, Map<String, Object?> placement, {Map<String, Object?>? parent}) =>
      w(id, 'kpi-card', placement,
          parent: parent,
          props: {'title': titulo},
          data: {
            'dataset': 'vendas.total',
            'params': {'regiao': '{{regiao}}', 'ativo': '{{ativo}}', 'busca': '{{busca}}', 'meta': '{{meta}}'},
            'mapping': {'value': 'total'},
          });

  Map<String, Object?> publicacao(List<Object?> widgets,
          {String modo = 'grid', List<Object?> nos = const [], List<Object?> ligacoes = const []}) =>
      {
        'id': 'r1',
        'dashboardId': 'd1',
        'number': 1,
        'datasets': ['vendas.total'],
        'document': {
          'schemaVersion': 1,
          'name': 'Comercial',
          'layout': modo == 'grid'
              ? {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8}
              : {'mode': 'canvas', 'width': 1000, 'height': 500, 'fit': 'contain'},
          'variables': [
            {
              'key': 'regiao',
              'type': 'string',
              'label': {'pt-BR': 'Região', 'en-US': 'Region'},
              'options': [
                {'value': 'norte', 'label': 'Norte'},
                {'value': 'sul', 'label': 'Sul'},
              ],
            },
            {'key': 'ativo', 'type': 'boolean', 'default': false},
            {'key': 'busca', 'type': 'string'},
            {
              'key': 'meta',
              'type': 'number',
              'options': [
                {'value': 10, 'label': 'Dez'},
                {'value': 20, 'label': 'Vinte'},
              ],
            },
          ],
          'widgets': widgets,
          if (nos.isNotEmpty) 'blueprint': {'nodes': nos, 'edges': ligacoes},
        },
      };

  // PNG 1x1 transparente.
  final png = base64Decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=');

  ({ArchBoardApi api, List<Map<String, dynamic>> params, List<http.BaseRequest> arquivos}) servidor(
      Map<String, Object?> pub) {
    final params = <Map<String, dynamic>>[];
    final arquivos = <http.BaseRequest>[];
    final api = ArchBoardApi(
      baseUrl: 'https://erp.exemplo/api',
      token: ({bool renovar = false}) async => 'tk',
      httpClient: MockClient((r) async {
        if (r.url.path.endsWith('/settings/viewer')) return json(<String, Object?>{});
        if (r.url.path.contains('/releases')) return json(pub);
        if (r.url.path.contains('/assets/')) {
          arquivos.add(r);
          return r.url.path.endsWith('/img1')
              ? http.Response.bytes(png, 200, headers: {'content-type': 'image/png'})
              : http.Response('', 404);
        }
        params.add(Map<String, dynamic>.from((jsonDecode(r.body) as Map)['params'] as Map));
        return json({
          'fields': [
            {'field': 'total', 'type': 'number'},
          ],
          'rows': [
            {'total': 1100},
          ],
        });
      }),
    );
    return (api: api, params: params, arquivos: arquivos);
  }

  Future<void> abrir(WidgetTester tester, ArchBoardApi api,
      {Size tamanho = const Size(1300, 1200), bool assentar = true, bool parado = false, void Function(Uri)? aoAbrirLink}) async {
    tester.view.physicalSize = tamanho;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final visualizador = ArchBoardViewer(api: api, releaseId: 'r1', aoAbrirLink: aoAbrirLink);
    final Widget raiz = parado
        ? Builder(
            builder: (context) =>
                MediaQuery(data: MediaQuery.of(context).copyWith(disableAnimations: true), child: visualizador))
        : visualizador;
    await tester.pumpWidget(MaterialApp(home: Scaffold(body: raiz)));
    if (assentar) {
      await tester.pumpAndSettle();
    } else {
      for (var i = 0; i < 10; i++) {
        await tester.pump(const Duration(milliseconds: 50));
      }
    }
  }

  testWidgets('abas: só a aba ativa aparece, com os filhos na grade interna; os filhos pedem dados', (tester) async {
    final s = servidor(publicacao([
      w('abas', 'tabs', lg(0, 0, 24, 20), props: {
        'tabs': [
          {'key': 'a', 'label': 'Vendas'},
          {
            'key': 'b',
            'label': {'pt-BR': 'Metas', 'en-US': 'Goals'},
          },
        ],
      }),
      kpi('k1', 'Faturamento', lg(0, 0, 12, 6), parent: {'id': 'abas', 'slot': 'a'}),
      kpi('k2', 'Meta do mês', lg(12, 0, 12, 6), parent: {'id': 'abas', 'slot': 'b'}),
    ]));
    await abrir(tester, s.api);
    expect(s.params, isNotEmpty);
    expect(find.text('Faturamento'), findsOneWidget);
    expect(find.text('Meta do mês'), findsNothing);
    expect(find.textContaining('sem versão nativa'), findsNothing);
    final abas = tester.getRect(find.byKey(const ValueKey('cell-abas')));
    final filho = tester.getRect(find.byKey(const ValueKey('cell-k1')));
    expect(abas.contains(filho.topLeft) && abas.contains(filho.bottomRight - const Offset(1, 1)), isTrue);
    // Grade interna na largura do pai: metade dela, e não do painel.
    expect(filho.width, lessThan(abas.width / 2));

    await tester.tap(find.text('Metas'));
    await tester.pumpAndSettle();
    expect(find.text('Meta do mês'), findsOneWidget);
    expect(find.text('Faturamento'), findsNothing);
  });

  testWidgets('grupo sem moldura; contêiner com título e filhos', (tester) async {
    final s = servidor(publicacao([
      w('g', 'group', lg(0, 0, 12, 10)),
      w('t', 'rich-text', lg(0, 0, 24, 6), parent: {'id': 'g'}, props: {'content': 'Dentro do grupo'}),
      w('c', 'container', lg(12, 0, 12, 10), props: {'title': 'Resumo'}),
      kpi('k', 'Faturamento', lg(0, 0, 24, 6), parent: {'id': 'c'}),
    ]));
    await abrir(tester, s.api);
    expect(find.text('Dentro do grupo'), findsOneWidget);
    expect(find.text('Resumo'), findsOneWidget);
    expect(find.text('Faturamento'), findsOneWidget);
    final grupo = tester.widget<Container>(find.byKey(const ValueKey('cell-g'))).decoration as BoxDecoration;
    expect(grupo.color, isNull);
    expect(grupo.border, isNull);
    final cont = tester.widget<Container>(find.byKey(const ValueKey('cell-c'))).decoration as BoxDecoration;
    expect(cont.color, isNotNull);
  });

  testWidgets('controles gravam a variável ligada e os widgets recarregam com o valor novo', (tester) async {
    final s = servidor(publicacao([
      kpi('k', 'Faturamento', lg(0, 0, 24, 6)),
      w('sel', 'select', lg(0, 6, 6, 4), props: {'variable': 'regiao'}),
      w('liga', 'switch', lg(6, 6, 6, 4), props: {'variable': 'ativo', 'label': 'Só ativos'}),
      w('busca', 'search', lg(12, 6, 6, 4), props: {'variable': 'busca'}),
      w('btn', 'button', lg(18, 6, 6, 4), props: {'variable': 'regiao', 'value': 'norte', 'label': 'Só o Norte'}),
      w('meta', 'select', lg(0, 10, 6, 4), props: {'variable': 'meta', 'label': 'Meta'}),
    ]));
    await abrir(tester, s.api);
    // Rótulo da variável no idioma do app quando o controle não tem o próprio.
    expect(find.text('Região'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('control-sel-null')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Sul').last);
    await tester.pumpAndSettle();
    expect(s.params.last['regiao'], 'sul');

    await tester.tap(find.text('Só o Norte'));
    await tester.pumpAndSettle();
    expect(s.params.last['regiao'], 'norte');
    expect(find.text('Norte'), findsOneWidget);

    await tester.tap(find.text('Só ativos'));
    await tester.pumpAndSettle();
    expect(s.params.last['ativo'], true);

    // Variável numérica: a opção escolhida volta a número.
    await tester.tap(find.byKey(const ValueKey('control-meta-null')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Vinte').last);
    await tester.pumpAndSettle();
    expect(s.params.last['meta'], 20);

    // Busca: grava 300 ms depois da última tecla.
    final antes = s.params.length;
    await tester.enterText(find.byKey(const ValueKey('control-busca')), 'abc');
    await tester.pump(const Duration(milliseconds: 250));
    await tester.pump();
    expect(s.params.length, antes);
    await tester.pump(const Duration(milliseconds: 100));
    await tester.pumpAndSettle();
    expect(s.params.last['busca'], 'abc');

    await tester.enterText(find.byKey(const ValueKey('control-busca')), '');
    await tester.pump(const Duration(milliseconds: 350));
    await tester.pumpAndSettle();
    expect(s.params.last.containsKey('busca') ? s.params.last['busca'] : null, anyOf(isNull, ''));
  });

  testWidgets('período: as opções dos presets e dos meses; escolher grava a variável', (tester) async {
    final pub = publicacao([
      w('per', 'date-range', lg(0, 0, 8, 4), props: {'variable': 'periodo', 'label': 'Período'}),
    ]);
    ((pub['document'] as Map)['variables'] as List).add({'key': 'periodo', 'type': 'dateRange', 'default': 'thisMonth'});
    final s = servidor(pub);
    await abrir(tester, s.api);
    expect(find.text('Este mês'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('control-per-thisMonth')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Ontem').last);
    await tester.pumpAndSettle();
    expect(find.text('Ontem'), findsOneWidget);
  });

  testWidgets('texto rico: negrito e link https entregue ao app; imagem do repositório com o token', (tester) async {
    final links = <Uri>[];
    final s = servidor(publicacao([
      w('t', 'rich-text', lg(0, 0, 12, 8), props: {
        'title': 'Avisos',
        'content': '# Metas\n**Olá**, veja [o site](https://integrall.tech) e [isto](http://x.exemplo)',
      }),
      w('img', 'image', lg(12, 0, 6, 8), props: {'asset': 'img1', 'alt': 'Logo'}),
      w('falta', 'image', lg(18, 0, 6, 8), props: {'asset': 'outra'}),
      w('vazia', 'image', lg(0, 8, 6, 8)),
    ]));
    await abrir(tester, s.api, aoAbrirLink: links.add);
    expect(find.text('Avisos'), findsOneWidget);
    expect(find.text('Metas'), findsOneWidget);
    final rico = tester.widgetList<RichText>(find.byType(RichText)).firstWhere((r) => r.text.toPlainText().contains('Olá'));
    expect(rico.text.toPlainText(), 'Olá, veja o site e [isto](http://x.exemplo)');
    final toques = <GestureRecognizer>[];
    rico.text.visitChildren((span) {
      if (span is TextSpan && span.recognizer != null) toques.add(span.recognizer!);
      return true;
    });
    expect(toques, hasLength(1));
    (toques.single as TapGestureRecognizer).onTap!();
    expect(links, [Uri.parse('https://integrall.tech')]);

    expect(s.arquivos.map((r) => r.url.path), containsAll(['/api/assets/img1', '/api/assets/outra']));
    expect(s.arquivos.first.headers['Authorization'], 'Bearer tk');
    expect(find.byKey(const ValueKey('image-ready')), findsOneWidget);
    expect(find.descendant(of: find.byKey(const ValueKey('cell-falta')), matching: find.byKey(const ValueKey('image-error'))),
        findsOneWidget);
    expect(find.descendant(of: find.byKey(const ValueKey('cell-vazia')), matching: find.byKey(const ValueKey('image-empty'))),
        findsOneWidget);
    expect(find.bySemanticsLabel('Logo'), findsOneWidget);
  });

  Map<String, Object?> carrossel() => publicacao([
        w('car', 'carousel', lg(0, 0, 24, 12), props: {
          'intervalSeconds': 5,
          'pages': [
            {'key': 'p1', 'label': 'Um'},
            {'key': 'p2', 'label': 'Dois'},
          ],
        }),
        w('t1', 'rich-text', lg(0, 0, 24, 4), parent: {'id': 'car', 'slot': 'p1'}, props: {'content': 'Primeira página'}),
        w('t2', 'rich-text', lg(0, 0, 24, 4), parent: {'id': 'car', 'slot': 'p2'}, props: {'content': 'Segunda página'}),
        w('dh', 'date-time', lg(0, 12, 12, 6), props: {'display': 'time'}),
        w('let', 'marquee', lg(12, 12, 12, 4), props: {'text': 'Produção acima da meta', 'speed': 120}),
      ]);

  testWidgets('carrossel troca de página no intervalo, pausa e navega; letreiro anda e pausa', (tester) async {
    final s = servidor(carrossel());
    await abrir(tester, s.api, assentar: false);
    expect(find.text('Primeira página'), findsOneWidget);
    expect(find.text('Página 1 de 2'), findsOneWidget);
    await tester.pump(const Duration(seconds: 5));
    await tester.pump();
    expect(find.text('Segunda página'), findsOneWidget);
    expect(find.text('Primeira página'), findsNothing);

    await tester.tap(find.byKey(const ValueKey('carousel-car-pause')));
    await tester.pump();
    await tester.pump(const Duration(seconds: 11));
    expect(find.text('Página 2 de 2'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('carousel-car-next')));
    await tester.pump();
    expect(find.text('Primeira página'), findsOneWidget);

    // Letreiro: o texto anda da direita para a esquerda; pausado, para.
    final pista = find.byKey(const ValueKey('marquee-track'));
    final x1 = tester.getTopLeft(pista).dx;
    await tester.pump(const Duration(milliseconds: 500));
    final x2 = tester.getTopLeft(pista).dx;
    expect(x2, lessThan(x1));
    await tester.tap(find.byKey(const ValueKey('marquee-pause')));
    await tester.pump();
    final x3 = tester.getTopLeft(pista).dx;
    await tester.pump(const Duration(milliseconds: 500));
    expect(tester.getTopLeft(pista).dx, x3);

    expect(find.byKey(const ValueKey('date-time-main')), findsOneWidget);
    expect(tester.widget<Text>(find.byKey(const ValueKey('date-time-main'))).data, matches(RegExp(r'^\d{2}:\d{2}$')));
  });

  testWidgets('com as animações desligadas: carrossel só troca pela pessoa, letreiro parado e inteiro', (tester) async {
    final s = servidor(carrossel());
    await abrir(tester, s.api, parado: true);
    await tester.pump(const Duration(seconds: 11));
    expect(find.text('Primeira página'), findsOneWidget);
    expect(find.byKey(const ValueKey('carousel-car-pause')), findsNothing);
    expect(find.byKey(const ValueKey('marquee-still')), findsOneWidget);
    expect(find.byKey(const ValueKey('marquee-pause')), findsNothing);
    await tester.tap(find.byKey(const ValueKey('carousel-car-prev')));
    await tester.pump();
    expect(find.text('Segunda página'), findsOneWidget);
  });

  testWidgets('canvas: filhos em pixels relativos ao pai', (tester) async {
    final s = servidor(publicacao([
      w('c', 'container', {'x': 100, 'y': 50, 'w': 400, 'h': 300}),
      w('k', 'rich-text', {'x': 20, 'y': 40, 'w': 100, 'h': 50}, parent: {'id': 'c'}, props: {'content': 'Filho'}),
    ], modo: 'canvas'));
    await abrir(tester, s.api, tamanho: const Size(500, 800));
    final pai = tester.getRect(find.byKey(const ValueKey('cell-c')));
    final filho = tester.getRect(find.byKey(const ValueKey('cell-k')));
    // Escala 0,5; dentro do contêiner, depois da borda (1) e do espaçamento (8).
    expect(filho.left - pai.left, closeTo((1 + 8 + 20) * 0.5, 0.01));
    expect(filho.top - pai.top, closeTo((1 + 8 + 40) * 0.5, 0.01));
    expect(filho.width, closeTo(50, 0.01));
    expect(find.text('Filho'), findsOneWidget);
  });

  testWidgets('popup de grupo mostra os filhos nativos, sem o aviso de versão nativa', (tester) async {
    final s = servidor(publicacao([
      w('btn', 'button', lg(0, 0, 6, 4), props: {'label': 'Detalhes'}),
      w('g', 'group', lg(0, 4, 24, 10), popupOnly: true, props: {'title': 'Detalhe'}),
      kpi('k', 'Faturamento', lg(0, 0, 24, 6), parent: {'id': 'g'}),
    ], nos: [
      {'id': 'b', 'kind': 'widget', 'ref': 'btn', 'x': 0, 'y': 0},
      {
        'id': 'p',
        'kind': 'popup',
        'x': 0,
        'y': 0,
        'target': {'type': 'group', 'ref': 'g'},
      },
    ], ligacoes: [
      {'from': 'b:click', 'to': 'p:open'},
    ]));
    await abrir(tester, s.api);
    expect(find.text('Faturamento'), findsNothing);
    await tester.tap(find.text('Detalhes'));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('popup-p')), findsOneWidget);
    expect(find.descendant(of: find.byKey(const ValueKey('popup-p')), matching: find.text('Faturamento')), findsOneWidget);
    expect(find.textContaining('versão nativa'), findsNothing);
  });
}
