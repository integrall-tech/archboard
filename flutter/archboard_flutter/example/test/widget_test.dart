import 'package:archboard_flutter_example/main.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// O exemplo abre o painel de demonstração, com os KPIs, o filtro de período e o ranking.
void main() {
  testWidgets('painel de demonstração', (tester) async {
    tester.view.physicalSize = const Size(1300, 1000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.runAsync(() async {
      await tester.pumpWidget(const ExemploApp());
      for (var i = 0; i < 20; i++) {
        await Future<void>.delayed(const Duration(milliseconds: 100));
        await tester.pump();
      }
    });
    expect(find.text('Faturamento'), findsOneWidget);
    expect(find.text('Período'), findsOneWidget);
    expect(find.text('Ana Ribeiro'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
