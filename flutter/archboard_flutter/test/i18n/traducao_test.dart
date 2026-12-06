import 'package:archboard_flutter/src/i18n/mensagens.g.dart';
import 'package:archboard_flutter/src/i18n/traducao.dart';
import 'package:flutter_test/flutter_test.dart';

/// Os idiomas do visualizador (tarefa 1.5): os mesmos textos do pacote React, nos três idiomas.
void main() {
  test('os três idiomas têm as mesmas chaves', () {
    expect(mensagens.keys, unorderedEquals(['pt-BR', 'en-US', 'es']));
    final chaves = mensagens['pt-BR']!.keys.toSet();
    expect(mensagens['en-US']!.keys.toSet(), chaves);
    expect(mensagens['es']!.keys.toSet(), chaves);
  });

  test('texto do React, com os valores', () {
    expect(Traducao('pt-BR')('widget.vazio'), 'Sem dados para exibir.');
    expect(Traducao('pt-BR')('widget.tipo-desconhecido', {'type': 'iframe'}),
        'O tipo de widget iframe não está disponível nesta aplicação.');
    expect(Traducao('pt-BR')('visualizador.offline', {'hora': '14:05'}), 'Sem conexão. Dados de 14:05.');
  });

  test('cadeia de idiomas: língua, variante e o padrão', () {
    expect(cadeiaDeIdiomas('en'), ['en-US', 'pt-BR']);
    expect(cadeiaDeIdiomas('es-AR'), ['es', 'pt-BR']);
    expect(cadeiaDeIdiomas('fr'), ['pt-BR']);
    expect(Traducao('en')('widget.vazio'), isNot(Traducao('pt-BR')('widget.vazio')));
  });

  test('a mensagem do app vence a do pacote; chave sem texto volta como está', () {
    final t = Traducao('pt-BR', doApp: {'pt-BR': {'widget.vazio': 'Nada por aqui.'}});
    expect(t('widget.vazio'), 'Nada por aqui.');
    expect(t('chave.inexistente'), 'chave.inexistente');
  });
}
