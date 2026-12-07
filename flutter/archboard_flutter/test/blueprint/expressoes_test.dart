import 'dart:convert';
import 'dart:io';

import 'package:archboard_flutter/src/blueprint/expressoes.dart';
import 'package:flutter_test/flutter_test.dart';

/// Suíte de conformidade da linguagem de expressões no interpretador Dart (tarefas 4.2 e 4.3; ADR-008). O TypeScript e
/// o Java rodam o mesmo arquivo: um resultado diferente falha o CI.
void main() {
  final suite = jsonDecode(File('../../schema/expressoes/conformidade.json').readAsStringSync()) as Map<String, dynamic>;
  final base = Map<String, dynamic>.from(suite['limites'] as Map);

  group('suíte de conformidade', () {
    for (final c in (suite['casos'] as List).cast<Map<String, dynamic>>()) {
      test(c['nome'], () {
        final l = {...base, ...?(c['limites'] as Map?)?.cast<String, dynamic>()};
        final limites = Limites(
            profundidade: l['profundidade'] as int, operacoes: l['operacoes'] as int, lista: l['lista'] as int);
        Object? obtido;
        try {
          obtido = {
            'resultado': compilar(c['expr'] as String, limites).avaliar(
                valor: c['valor'], variaveis: Map<String, Object?>.from(c['variaveis'] as Map? ?? const {})),
          };
        } on ErroDeExpressao catch (e) {
          obtido = {
            'erro': {'tipo': e.tipo, 'motivo': e.motivo},
          };
        }
        expect(obtido, c.containsKey('erro') ? {'erro': c['erro']} : {'resultado': c['resultado']});
      });
    }
  });

  group('além da suíte', () {
    test('validar devolve o erro sem lançar; expressão válida é null', () {
      expect(validar('valor.total > 1'), isNull);
      expect(validar('window.x')?.motivo, 'nome-desconhecido');
    });

    test('hoje e agora no formato da referência', () {
      expect(compilar('hoje()').avaliar(), matches(RegExp(r'^\d{4}-\d{2}-\d{2}$')));
      expect(compilar('agora()').avaliar(), matches(RegExp(r'^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$')));
    });

    test('número em texto como o JavaScript', () {
      expect(numeroEmTexto(1.5e-7), '0.00000015');
      expect(numeroEmTexto(1e21), '1000000000000000000000');
      expect(numeroEmTexto(-0.0), '0');
      expect(numeroEmTexto(3), '3');
      expect(numeroEmTexto(0.1 + 0.2), '0.30000000000000004');
      expect(numeroEmTexto(-1.25e-8), '-0.0000000125');
    });

    test('inteiro grande não estoura: segue o double, como no JavaScript', () {
      expect(compilar('9007199254740992 * 4096').avaliar(), 9007199254740992 * 4096.0);
    });
  });
}
