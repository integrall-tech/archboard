import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/src/modelo/painel.g.dart';
import 'package:flutter_test/flutter_test.dart';

/// Os tipos gerados do esquema (tarefa 1.2): os painéis válidos do repositório voltam iguais, com os campos que o
/// esquema não define preservados (ADR-012, item 5).
void main() {
  final pasta = Directory('../../schema/exemplos/validos');
  final exemplos = pasta.listSync().whereType<File>().where((f) => f.path.endsWith('.json')).toList()
    ..sort((a, b) => a.path.compareTo(b.path));

  test('há exemplos válidos para conferir', () {
    expect(exemplos, isNotEmpty);
  });

  for (final arquivo in exemplos) {
    test('ida e volta: ${arquivo.uri.pathSegments.last}', () {
      final original = jsonDecode(arquivo.readAsStringSync()) as Map<String, dynamic>;
      final painel = Dashboard.fromJson(original);
      final volta = jsonDecode(jsonEncode(painel.toJson()));
      expect(volta, equals(original));
    });
  }

  test('campo desconhecido no widget é preservado', () {
    final json = {
      'schemaVersion': 1,
      'name': 'Teste',
      'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16},
      'widgets': [
        {
          'id': 'w1',
          'type': 'kpi-card',
          'typeVersion': 1,
          'placement': {'lg': {'x': 0, 'y': 0, 'w': 6, 'h': 3}},
          'futuro': {'qualquer': true},
        },
      ],
    };
    final painel = Dashboard.fromJson(json);
    expect(painel.widgets.single.extras['futuro'], {'qualquer': true});
    expect(painel.toJson()['widgets'][0]['futuro'], {'qualquer': true});
  });
}
