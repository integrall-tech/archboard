// Capturas de tela do README e do pub.dev (campo `screenshots` do pubspec do pacote), com os painéis de demonstração
// do exemplo e a fonte Roboto do Flutter SDK, para o texto sair de verdade, e não com a fonte de teste.
//
// Fica fora de `test/`: o `flutter test` comum e o CI não rodam. Para gerar de novo, no diretório `example`:
//
//   flutter test test_capturas
//
// As imagens vão para `doc/screenshots/` do pacote. Os números mudam com o mês (o período é "este mês"). No macOS, a
// "Arial Unicode" do sistema entra só como fonte de reserva para símbolos que a Roboto não tem (as setas de variação),
// como a reserva do sistema faz no aparelho; a fonte não vai para o repositório, só a imagem.
import 'dart:io';
import 'dart:ui' as ui;

import 'package:archboard_flutter/archboard_flutter.dart';
// O recorte das UFs é lido antes, fora do relógio falso do teste.
// ignore: implementation_imports
import 'package:archboard_flutter/src/widgets/mapa.dart' show recorteDasUfs;
import 'package:archboard_flutter_example/demonstracao.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

/// Carrega uma família de fontes dos arquivos do Flutter SDK.
Future<void> _fonte(String familia, List<String> arquivos) async {
  final pasta = '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/material_fonts';
  final loader = FontLoader(familia);
  for (final a in arquivos) {
    loader.addFont(File('$pasta/$a').readAsBytes().then((b) => ByteData.view(b.buffer)));
  }
  await loader.load();
}

void main() {
  const reserva = '/System/Library/Fonts/Supplemental/Arial Unicode.ttf';
  setUpAll(() async {
    await _fonte('Roboto', ['Roboto-Regular.ttf', 'Roboto-Medium.ttf', 'Roboto-Bold.ttf']);
    await _fonte('MaterialIcons', ['MaterialIcons-Regular.otf']);
    if (File(reserva).existsSync()) {
      await (FontLoader('Reserva')..addFont(File(reserva).readAsBytes().then((b) => ByteData.view(b.buffer)))).load();
    }
  });

  Future<void> capturar(WidgetTester tester, String nome, String painel,
      {required Size tamanho, double escala = 2, bool escuro = false, bool barra = true}) async {
    await tester.runAsync(recorteDasUfs);
    tester.view.physicalSize = tamanho * escala;
    tester.view.devicePixelRatio = escala;
    addTearDown(tester.view.reset);
    final api = ArchBoardApi(
      baseUrl: 'https://demonstracao.local/api/v1/archboard',
      token: ({bool renovar = false}) async => 'demonstracao',
      httpClient: clienteDeDemonstracao(),
    );
    final visualizador = ArchBoardViewer(api: api, releaseId: painel);
    await tester.pumpWidget(RepaintBoundary(
      key: const ValueKey('captura'),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: ThemeData(colorSchemeSeed: const Color(0xFF1C7ED6), fontFamily: 'Roboto', fontFamilyFallback: const ['Reserva']),
        darkTheme: ThemeData(colorSchemeSeed: const Color(0xFF1C7ED6), brightness: Brightness.dark, fontFamily: 'Roboto', fontFamilyFallback: const ['Reserva']),
        themeMode: escuro ? ThemeMode.dark : ThemeMode.light,
        home: barra
            ? Scaffold(appBar: AppBar(title: const Text('ArchBoard')), body: SafeArea(child: visualizador))
            : Scaffold(body: visualizador),
      ),
    ));
    for (var i = 0; i < 20; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
    // Captura na escala pedida (o comparador de imagens do teste grava em escala 1).
    final limite = tester.renderObject<RenderRepaintBoundary>(find.byKey(const ValueKey('captura')));
    await tester.runAsync(() async {
      final imagem = await limite.toImage(pixelRatio: escala);
      final png = await imagem.toByteData(format: ui.ImageByteFormat.png);
      File('../doc/screenshots/$nome.png')
        ..createSync(recursive: true)
        ..writeAsBytesSync(png!.buffer.asUint8List());
    });
  }

  const celular = Size(390, 844);
  const tablet = Size(1180, 820);

  testWidgets('painel comercial no celular, tema claro', (t) => capturar(t, 'celular-claro', 'demo', tamanho: celular));
  testWidgets('painel comercial no celular, tema escuro', (t) => capturar(t, 'celular-escuro', 'demo', tamanho: celular, escuro: true));
  testWidgets('painel comercial no tablet', (t) => capturar(t, 'tablet', 'demo', tamanho: tablet, escala: 1.5));
  testWidgets('telão no canvas', (t) => capturar(t, 'telao', 'telao', tamanho: const Size(1280, 720), escala: 1.5, barra: false));
  testWidgets('mapa por UF', (t) => capturar(t, 'mapa', 'mapa', tamanho: celular));
}
