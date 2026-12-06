// Confere as licenças das dependências de produção do pacote Dart (ADR-010, ADR-017; add-flutter-renderer, tarefa 1.4).
// Lê o LICENSE de cada pacote no cache do pub (pelo .dart_tool/package_config.json), classifica pelo texto e falha se a
// licença não for MIT, ISC, BSD ou Apache-2.0, ou se o pacote não estiver no THIRD_PARTY.md. O Flutter SDK (flutter,
// sky_engine) é plataforma do app hospedeiro, como o JRE no Java, e fica de fora.
// Rode com: dart run tool/verificar_licencas.dart (depois de "flutter pub get").
import 'dart:convert';
import 'dart:io';

const plataforma = {'flutter', 'sky_engine'};

String? classificar(String texto) {
  if (texto.contains('Apache License') && texto.contains('Version 2.0')) return 'Apache-2.0';
  if (texto.contains('Permission is hereby granted, free of charge')) return 'MIT';
  if (texto.contains('Permission to use, copy, modify, and/or distribute')) return 'ISC';
  if (texto.contains('Redistribution and use in source and binary forms')) {
    return texto.contains('Neither the name') ? 'BSD-3-Clause' : 'BSD-2-Clause';
  }
  return null;
}

void main() {
  final deps = jsonDecode(Process.runSync('dart', ['pub', 'deps', '--json']).stdout as String) as Map<String, dynamic>;
  final pacotes = {for (final p in deps['packages'] as List) (p as Map)['name'] as String: p};
  // Produção: a partir das dependências diretas de "dependencies", sem as de desenvolvimento.
  final raiz = pacotes.values.firstWhere((p) => p['kind'] == 'root');
  final visitados = <String>{};
  final fila = [...(raiz['directDependencies'] as List).cast<String>()];
  while (fila.isNotEmpty) {
    final n = fila.removeLast();
    if (!visitados.add(n)) continue;
    fila.addAll(((pacotes[n]?['dependencies'] as List?) ?? const []).cast<String>());
  }
  final config = jsonDecode(File('.dart_tool/package_config.json').readAsStringSync()) as Map<String, dynamic>;
  final raizes = {
    for (final p in config['packages'] as List)
      (p as Map)['name'] as String: Uri.parse(p['rootUri'] as String),
  };
  final registro = File('../../THIRD_PARTY.md').readAsStringSync();
  final falhas = <String>[];
  for (final nome in (visitados.toList()..sort())) {
    if (plataforma.contains(nome)) continue;
    final versao = pacotes[nome]?['version'];
    final uri = raizes[nome]!;
    final dir = Directory.fromUri(uri.isAbsolute ? uri : Directory('.dart_tool').uri.resolveUri(uri));
    final arquivo = dir.listSync().whereType<File>().where((f) => f.uri.pathSegments.last.startsWith('LICENSE')).firstOrNull;
    final licenca = arquivo == null ? null : classificar(arquivo.readAsStringSync());
    if (licenca == null) falhas.add('$nome $versao: licença não reconhecida ou sem arquivo LICENSE');
    if (!registro.contains('`$nome`') || !registro.contains('| $versao |')) {
      falhas.add('$nome $versao: ausente do THIRD_PARTY.md');
    }
    stdout.writeln('$nome $versao ${licenca ?? '?'}');
  }
  if (falhas.isNotEmpty) {
    stderr.writeln('\nFalhas:\n${falhas.join('\n')}');
    exit(1);
  }
  stdout.writeln('\n${visitados.length - plataforma.where(visitados.contains).length} dependências conferidas.');
}
