import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter_test/flutter_test.dart';

/// Tarefa 6.1: o registro nativo é exatamente a lista de `schema/plataformas/flutter.json`, que o pacote React usa
/// para declarar `platforms` e avisar o autor quando o widget não aparece no app. Widget nativo novo entra nos dois.
void main() {
  test('o registro nativo é a lista comum de tipos com versão no Flutter', () {
    final lista = jsonDecode(File('../../schema/plataformas/flutter.json').readAsStringSync()) as Map<String, dynamic>;
    final tipos = (lista['tipos'] as List).cast<String>();
    expect(widgetsNativos.tipos.toList()..sort(), [...tipos]..sort(),
        reason: 'atualize schema/plataformas/flutter.json junto com o registro nativo');
  });
}
