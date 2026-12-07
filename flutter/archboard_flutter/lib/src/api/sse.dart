/// Leitura de um canal SSE (tarefa 5.1; ADR-011 e adendo), como o `sse.ts` do pacote React: o canal é lido do corpo
/// da resposta, em fluxo, com os cabeçalhos do cliente (idioma, `Authorization`); a retomada envia `Last-Event-ID`.
library;

import 'dart:async';
import 'dart:convert';

/// Um evento do canal: `data` (com id) ou `status`.
class EventoDoCanal {
  const EventoDoCanal({this.id, required this.evento, this.dados});

  final String? id;

  /// O campo `event` do SSE (`message` quando ausente).
  final String evento;

  /// O `data` lido como JSON; texto puro quando não é JSON.
  final Object? dados;
}

/// Um bloco SSE em evento; comentário (batimento) e bloco sem dados não viram evento.
EventoDoCanal? eventoDoBloco(String bloco) {
  String? id;
  var nome = 'message';
  final dados = <String>[];
  for (final linha in bloco.split(RegExp(r'\r?\n'))) {
    if (linha.isEmpty || linha.startsWith(':')) continue;
    final i = linha.indexOf(':');
    final campo = i < 0 ? linha : linha.substring(0, i);
    var valor = i < 0 ? '' : linha.substring(i + 1);
    if (valor.startsWith(' ')) valor = valor.substring(1);
    switch (campo) {
      case 'id':
        id = valor;
      case 'event':
        nome = valor;
      case 'data':
        dados.add(valor);
    }
  }
  if (dados.isEmpty) return null;
  final texto = dados.join('\n');
  Object? lido = texto;
  try {
    lido = jsonDecode(texto);
  } on FormatException {
    // texto puro
  }
  return EventoDoCanal(id: id, evento: nome, dados: lido);
}

/// Os eventos de um corpo SSE em bytes. Eventos separados por linha em branco (`\n\n` ou `\r\n\r\n`).
///
/// Transformador, e não gerador `async*`: cancelar a assinatura solta o corpo na hora, mesmo sem chegar nada (o gerador
/// só pararia no próximo evento).
Stream<EventoDoCanal> eventosSse(Stream<List<int>> corpo) {
  var resto = '';
  return corpo
      .transform(utf8.decoder)
      .transform(
        StreamTransformer<String, EventoDoCanal>.fromHandlers(
          handleData: (pedaco, saida) {
            resto += pedaco;
            for (;;) {
              final fim = _proximoFim(resto);
              if (fim == null) break;
              final ev = eventoDoBloco(resto.substring(0, fim.$1));
              resto = resto.substring(fim.$1 + fim.$2);
              if (ev != null) saida.add(ev);
            }
          },
        ),
      );
}

/// Posição e tamanho do próximo separador.
(int, int)? _proximoFim(String texto) {
  final a = texto.indexOf('\n\n');
  final b = texto.indexOf('\r\n\r\n');
  if (a < 0 && b < 0) return null;
  if (b < 0 || (a >= 0 && a < b)) return (a, 2);
  return (b, 4);
}
