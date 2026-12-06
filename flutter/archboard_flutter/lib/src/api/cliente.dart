import 'dart:convert';

import 'package:http/http.dart' as http;

import 'problema.dart';
import 'tipos.dart';

/// O token que o app hospedeiro fornece (spec flutter-viewer, "Escopo e token do app"). Com [renovar], o app obtém um
/// novo: o pacote pede assim depois de um 401 e repete a chamada uma vez. O pacote não guarda credencial nenhuma.
typedef TokenProvider = Future<String?> Function({bool renovar});

/// Cliente da API do ArchBoard para o visualizador: publicação, dados e parâmetros do visualizador. É o mesmo contrato
/// do cliente React; nenhum formato próprio (ADR-014, item 2).
class ArchBoardApi {
  ArchBoardApi({required String baseUrl, required this.token, this.locale, http.Client? httpClient})
      : baseUrl = baseUrl.replaceAll(RegExp(r'/+$'), ''),
        _http = httpClient ?? http.Client();

  static const _problemJson = 'application/problem+json';

  final String baseUrl;
  final TokenProvider token;

  /// Vai em `Accept-Language`: as mensagens de erro do servidor vêm no idioma do app.
  final String? locale;
  final http.Client _http;

  /// A publicação pelo identificador.
  Future<Release> release(String id) async =>
      Release.fromJson(await _chamar('GET', '/releases/${Uri.encodeComponent(id)}'));

  /// A publicação do slot que o servidor escolhe para o usuário (RFC-004, seção 3).
  Future<Release> releaseForSlot(String slot) async =>
      Release.fromJson(await _chamar('GET', '/releases?slot=${Uri.encodeQueryComponent(slot)}'));

  /// Os dados de um widget de uma publicação.
  Future<DataResponse> queryData(DataRequest pedido) async =>
      DataResponse.fromJson(await _chamar('POST', '/data', pedido.toJson()));

  /// Os valores efetivos que o visualizador usa (`mobile.offline-cache`, limites das expressões...).
  Future<Map<String, dynamic>> viewerSettings() => _chamar('GET', '/settings/viewer');

  void close() => _http.close();

  Future<Map<String, dynamic>> _chamar(String metodo, String caminho, [Object? corpo]) async {
    var resposta = await _enviar(metodo, caminho, corpo, await token());
    if (resposta.statusCode == 401) {
      // Token expirado: o app fornece outro, e a chamada se repete uma vez só.
      resposta = await _enviar(metodo, caminho, corpo, await token(renovar: true));
    }
    return _ler(resposta);
  }

  Future<http.Response> _enviar(String metodo, String caminho, Object? corpo, String? tokenAtual) async {
    final cabecalhos = <String, String>{'Accept': 'application/json, $_problemJson'};
    if (locale != null) cabecalhos['Accept-Language'] = locale!;
    if (tokenAtual != null && tokenAtual.isNotEmpty) cabecalhos['Authorization'] = 'Bearer $tokenAtual';
    if (corpo != null) cabecalhos['Content-Type'] = 'application/json';
    final pedido = http.Request(metodo, Uri.parse('$baseUrl$caminho'))..headers.addAll(cabecalhos);
    if (corpo != null) pedido.body = jsonEncode(corpo);
    try {
      return await http.Response.fromStream(await _http.send(pedido));
    } catch (causa) {
      throw ArchBoardProblem(status: 0, code: ClientError.network, cause: causa);
    }
  }

  Map<String, dynamic> _ler(http.Response resposta) {
    final texto = utf8.decode(resposta.bodyBytes);
    Object? lido;
    if (texto.isNotEmpty) {
      try {
        lido = jsonDecode(texto);
      } on FormatException catch (causa) {
        if (resposta.statusCode < 400) {
          throw ArchBoardProblem(status: resposta.statusCode, code: ClientError.invalidResponse, cause: causa);
        }
      }
    }
    if (resposta.statusCode >= 400) {
      final ehProblema = (resposta.headers['content-type'] ?? '').contains(_problemJson) ||
          (lido is Map && lido.containsKey('code'));
      throw ehProblema
          ? ArchBoardProblem.fromBody(resposta.statusCode, lido)
          : ArchBoardProblem(
              status: resposta.statusCode, code: ClientError.http, extensions: {'status': resposta.statusCode});
    }
    if (lido is! Map) {
      throw ArchBoardProblem(status: resposta.statusCode, code: ClientError.invalidResponse);
    }
    return Map<String, dynamic>.from(lido);
  }
}
