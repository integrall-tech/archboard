import 'package:archboard_flutter/src/widgets/conteudo.dart';
import 'package:flutter/painting.dart';
import 'package:flutter_test/flutter_test.dart';

/// Regras dos widgets de conteúdo (tarefa 3.4), como as do `markdown.tsx` e do `conteudo.tsx` do web.
void main() {
  group('markdown restrito', () {
    String descrever(BlocoDeTexto b) => switch (b) {
          Titulo(:final nivel, :final texto) => 'h$nivel:$texto',
          Paragrafo(:final texto) => 'p:$texto',
          Lista(:final ordenada, :final itens) => '${ordenada ? 'ol' : 'ul'}:${itens.join('|')}',
        };

    test('títulos, parágrafos juntando linhas, listas e troca de tipo de lista', () {
      final blocos = blocosDoMarkdown('# Metas\r\nlinha 1\nlinha 2\n\n- a\n* b\n1. um\n2) dois\ntexto\n#### não é título');
      expect(blocos.map(descrever), [
        'h1:Metas',
        'p:linha 1 linha 2',
        'ul:a|b',
        'ol:um|dois',
        'p:texto #### não é título',
      ]);
    });

    test('só https vira link', () {
      expect(linkSeguro('https://integrall.tech/x'), Uri.parse('https://integrall.tech/x'));
      expect(linkSeguro('http://integrall.tech'), isNull);
      expect(linkSeguro('javascript:alert(1)'), isNull);
      expect(linkSeguro('https:sem-host'), isNull);
    });

    test('negrito, itálico e link; link com outro esquema fica como texto', () {
      const link = TextStyle(decoration: TextDecoration.underline);
      final t = TextSpan(
          children: trechosDoTexto('**Meta** _batida_, veja [o painel](https://x.exemplo) e [isto](javascript:x)', link: link));
      expect(t.toPlainText(), 'Meta batida, veja o painel e [isto](javascript:x)');
      final partes = t.children!.cast<TextSpan>();
      expect(partes[0].style?.fontWeight, FontWeight.w700);
      expect(partes[2].style?.fontStyle, FontStyle.italic);
      expect(partes.where((p) => p.style == link), hasLength(1));
    });
  });

  test('data por extenso e hora no idioma do app', () {
    final d = DateTime(2026, 12, 7, 9, 5, 3);
    final pt = textoDaDataHora(d, 'pt-BR');
    expect(pt.hora, '09:05');
    expect(pt.data, contains('dezembro'));
    expect(pt.data.toLowerCase(), contains('segunda'));
    expect(textoDaDataHora(d, 'pt-BR', segundos: true).hora, '09:05:03');
    expect(textoDaDataHora(d, 'en-US').data, contains('December'));
    expect(textoDaDataHora(d, 'es').data, contains('diciembre'));
  });
}
