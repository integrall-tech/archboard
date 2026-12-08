/// O que o visualizador guarda no aparelho para abrir sem conexão (tarefa 5.3; ADR-014, item 9; RFC-005,
/// `mobile.offline-cache`): a última publicação e os últimos dados de cada chamada, com a hora da atualização.
///
/// Credencial não entra aqui: o token é do app e não é gravado; datasets e conexões nunca chegam ao aparelho.
///
/// **Uma guarda por usuário.** O app cria a guarda numa pasta só daquele usuário (e tenant): é o que impede que os
/// dados de um apareçam para outro no mesmo aparelho. Sem guarda, o visualizador não grava nada.
library;

import 'dart:convert';
import 'dart:io';

import '../api/tipos.dart';

/// Leitura e gravação por chave. O app pode trocar por outra (cofre do sistema, banco local).
abstract interface class GuardaLocal {
  Future<String?> ler(String chave);
  Future<void> gravar(String chave, String valor);
}

/// Um arquivo por chave numa pasta do app (por exemplo, a de cache do `path_provider`, fora do
/// backup, mais o tenant e o usuário; o app a apaga no logout).
class GuardaEmArquivos implements GuardaLocal {
  GuardaEmArquivos(this.pasta);

  final Directory pasta;

  // O nome do arquivo é um hash da chave (a chave leva parâmetros, que não servem como nome). A chave inteira vai dentro
  // do arquivo e é conferida na leitura: duas chaves com o mesmo hash dão só "não guardado", nunca o dado da outra.
  File _arquivo(String chave) {
    var h = 0xcbf29ce484222325;
    for (final b in utf8.encode(chave)) {
      h = (h ^ b) * 0x100000001b3;
    }
    return File('${pasta.path}/${h.toUnsigned(64).toRadixString(16).padLeft(16, '0')}.json');
  }

  @override
  Future<String?> ler(String chave) async {
    try {
      final f = _arquivo(chave);
      if (!await f.exists()) return null;
      final m = jsonDecode(await f.readAsString());
      return m is Map && m['chave'] == chave && m['valor'] is String ? m['valor'] as String : null;
    } on FileSystemException {
      return null;
    } on FormatException {
      return null;
    }
  }

  @override
  Future<void> gravar(String chave, String valor) async {
    try {
      await pasta.create(recursive: true);
      // Grava ao lado e troca: um painel aberto no meio da gravação não lê arquivo pela metade.
      final destino = _arquivo(chave);
      final temporario = File('${destino.path}.tmp');
      await temporario.writeAsString(jsonEncode({'chave': chave, 'valor': valor}), flush: true);
      await temporario.rename(destino.path);
    } on FileSystemException {
      // Sem espaço ou sem permissão: o painel segue sem guardar.
    }
  }
}

/// Guarda em memória, para testes e para apps que não querem disco.
class GuardaEmMemoria implements GuardaLocal {
  final valores = <String, String>{};

  @override
  Future<String?> ler(String chave) async => valores[chave];

  @override
  Future<void> gravar(String chave, String valor) async => valores[chave] = valor;
}

/// As chaves e o formato do que o visualizador guarda. A base da API entra na chave: duas instalações no mesmo app
/// não se misturam.
class CacheDoPainel {
  CacheDoPainel(this.guarda, this.baseUrl);

  final GuardaLocal guarda;
  final String baseUrl;

  String _publicacao(String? releaseId, String? slot) =>
      'archboard|$baseUrl|publicacao|${releaseId != null ? 'r:$releaseId' : 's:$slot'}';
  String _configuracao() => 'archboard|$baseUrl|configuracao';
  String _dados(String releaseId, String chamada) => 'archboard|$baseUrl|dados|$releaseId|$chamada';

  Future<void> gravarPublicacao(String? releaseId, String? slot, Release r, Map<String, Object?> configuracao) async {
    await guarda.gravar(_publicacao(releaseId, slot), jsonEncode(r.toJson()));
    await guarda.gravar(_configuracao(), jsonEncode(configuracao));
  }

  Future<({Release publicacao, Map<String, Object?> configuracao})?> lerPublicacao(String? releaseId, String? slot) async {
    try {
      final r = await guarda.ler(_publicacao(releaseId, slot));
      if (r == null) return null;
      final c = await guarda.ler(_configuracao());
      return (
        publicacao: Release.fromJson(jsonDecode(r) as Map<String, dynamic>),
        configuracao: c == null ? <String, Object?>{} : Map<String, Object?>.from(jsonDecode(c) as Map),
      );
    } on FormatException {
      return null;
    }
  }

  Future<void> gravarDados(String releaseId, String chamada, DataResponse d, DateTime atualizadoEm) => guarda.gravar(
      _dados(releaseId, chamada), jsonEncode({'atualizadoEm': atualizadoEm.toUtc().toIso8601String(), 'resposta': d.toJson()}));

  Future<({DataResponse resposta, DateTime atualizadoEm})?> lerDados(String releaseId, String chamada) async {
    try {
      final v = await guarda.ler(_dados(releaseId, chamada));
      if (v == null) return null;
      final m = jsonDecode(v) as Map<String, dynamic>;
      return (
        resposta: DataResponse.fromJson(Map<String, dynamic>.from(m['resposta'] as Map)),
        atualizadoEm: DateTime.parse(m['atualizadoEm'] as String).toLocal(),
      );
    } on FormatException {
      return null;
    } on TypeError {
      return null;
    }
  }
}
