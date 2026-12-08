import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;

import 'problema.dart';
import 'sse.dart';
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

  /// O conteúdo de um arquivo do repositório do tenant (widget `image`), pelo id. Fica só em memória: o pacote não
  /// grava arquivo no aparelho, e URL externa nunca é usada.
  Future<Uint8List> arquivo(String id) async {
    final resposta = await _responder('GET', '/assets/${Uri.encodeComponent(id)}', null, aceitar: '*/*');
    if (resposta.statusCode >= 400) _ler(resposta);
    return resposta.bodyBytes;
  }

  /// Abre o canal de tempo real de um dataset `stream` (RFC-002, seções 4.1 e 8) e chama [aoEvento] a cada evento até
  /// o servidor fechar. Termina sem erro quando [cancelado] completa. Recusa do servidor vem como [ArchBoardProblem]
  /// com o status da resposta; falha de rede, com status 0. Depois de um 401, pede novo token e tenta uma vez mais.
  Future<void> abrirCanal(CanalDeTempoReal canal, void Function(EventoDoCanal evento) aoEvento,
      {String? ultimoId, Future<void>? cancelado}) async {
    final caminho = '/streams/${Uri.encodeComponent(canal.dataset)}?'
        'releaseId=${Uri.encodeQueryComponent(canal.releaseId)}&widgetId=${Uri.encodeQueryComponent(canal.widgetId)}';
    var cancelou = false;
    unawaited(cancelado?.then((_) => cancelou = true));
    var resposta = await _abrirCanal(caminho, await token(), ultimoId, cancelado);
    if (resposta != null && resposta.statusCode == 401 && !cancelou) {
      unawaited(resposta.stream.drain<void>().catchError((Object _) {}));
      resposta = await _abrirCanal(caminho, await token(renovar: true), ultimoId, cancelado);
    }
    if (resposta == null || cancelou) return;
    if (resposta.statusCode >= 400) {
      _ler(await http.Response.fromStream(resposta));
      return;
    }
    final fim = Completer<void>();
    final assinatura = eventosSse(resposta.stream).listen(
      aoEvento,
      onError: (Object causa) {
        if (fim.isCompleted) return;
        cancelou ? fim.complete() : fim.completeError(ArchBoardProblem(status: 0, code: ClientError.network, cause: causa));
      },
      onDone: () {
        if (!fim.isCompleted) fim.complete();
      },
      cancelOnError: true,
    );
    // Cancelado: para de ler na hora, mesmo com um cliente HTTP que não interrompe a resposta.
    unawaited(cancelado?.then((_) async {
      await assinatura.cancel();
      if (!fim.isCompleted) fim.complete();
    }));
    return fim.future;
  }

  Future<http.StreamedResponse?> _abrirCanal(
      String caminho, String? tokenAtual, String? ultimoId, Future<void>? cancelado) async {
    final cabecalhos = <String, String>{'Accept': 'text/event-stream, $_problemJson'};
    if (locale != null) cabecalhos['Accept-Language'] = locale!;
    if (tokenAtual != null && tokenAtual.isNotEmpty) cabecalhos['Authorization'] = 'Bearer $tokenAtual';
    if (ultimoId != null) cabecalhos['Last-Event-ID'] = ultimoId;
    final pedido = http.AbortableRequest('GET', Uri.parse('$baseUrl$caminho'), abortTrigger: cancelado)
      ..headers.addAll(cabecalhos);
    try {
      return await _http.send(pedido);
    } on http.RequestAbortedException {
      return null;
    } catch (causa) {
      throw ArchBoardProblem(status: 0, code: ClientError.network, cause: causa);
    }
  }

  void close() => _http.close();

  Future<Map<String, dynamic>> _chamar(String metodo, String caminho, [Object? corpo]) async =>
      _ler(await _responder(metodo, caminho, corpo));

  Future<http.Response> _responder(String metodo, String caminho, Object? corpo, {String? aceitar}) async {
    var resposta = await _enviar(metodo, caminho, corpo, await token(), aceitar);
    if (resposta.statusCode == 401) {
      // Token expirado: o app fornece outro, e a chamada se repete uma vez só.
      resposta = await _enviar(metodo, caminho, corpo, await token(renovar: true), aceitar);
    }
    return resposta;
  }

  Future<http.Response> _enviar(String metodo, String caminho, Object? corpo, String? tokenAtual, String? aceitar) async {
    final cabecalhos = <String, String>{'Accept': '${aceitar ?? 'application/json'}, $_problemJson'};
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
