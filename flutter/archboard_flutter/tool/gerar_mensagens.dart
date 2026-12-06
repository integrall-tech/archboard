// Gera lib/src/i18n/mensagens.g.dart a partir das mensagens do pacote React (tarefa 1.5): o texto do visualizador não é
// digitado de novo, e web e app dizem o mesmo. Só as chaves `widget.*` e `visualizador.*`, nos três idiomas.
// O CI regenera e falha se houver diferença. Rode com: dart run tool/gerar_mensagens.dart
import 'dart:convert';
import 'dart:io';

const origem = '../../web/archboard-react/src/i18n/mensagens';
const destino = 'lib/src/i18n/mensagens.g.dart';
const idiomas = ['pt-BR', 'en-US', 'es'];
const prefixos = ['widget.', 'visualizador.', 'periodo.', 'filtro.'];

void main() {
  final saida = StringBuffer()
    ..writeln('// Gerado de web/archboard-react/src/i18n/mensagens/*.json por tool/gerar_mensagens.dart. Não edite à mão:')
    ..writeln('// altere as mensagens do pacote React e rode "dart run tool/gerar_mensagens.dart".')
    ..writeln()
    ..writeln('/// As mensagens do visualizador por idioma.')
    ..writeln('const Map<String, Map<String, String>> mensagens = {');
  for (final idioma in idiomas) {
    final todas = jsonDecode(File('$origem/$idioma.json').readAsStringSync()) as Map<String, dynamic>;
    final chaves = todas.keys.where((k) => prefixos.any(k.startsWith) && todas[k] is String).toList()..sort();
    saida.writeln("  '$idioma': {");
    for (final k in chaves) {
      saida.writeln('    ${jsonEncode(k).replaceAll(r'$', r'\$')}: ${jsonEncode(todas[k]).replaceAll(r'$', r'\$')},');
    }
    saida.writeln('  },');
  }
  saida.writeln('};');
  File(destino)
    ..createSync(recursive: true)
    ..writeAsStringSync(saida.toString());
  stdout.writeln('mensagens em $destino');
}
