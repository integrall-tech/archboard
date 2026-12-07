/// Canais de tempo real do visualizador (tarefas 5.1 e 5.2; ADR-011 e adendo), como o `tempoReal.ts` do pacote React.
/// Um canal por dataset `stream`, compartilhado pelos widgets que o usam. Aplica `replace` (troca os dados) e `append`
/// (acrescenta e guarda no máximo `window` linhas). Ao cair, reconecta com espera crescente e `Last-Event-ID`; recusa
/// do servidor (403, 429...) não é repetida logo em seguida. Um por visualizador: nada global.
///
/// O transporte fica atrás de [AbrirCanal]. O servidor só oferece SSE (ADR-011, adendo, item 5: o `websocket` está
/// adiado); quando houver, entra outra função com a mesma assinatura, sem mudar os canais.
library;

import 'dart:async';

import 'package:flutter/foundation.dart';

import '../api/problema.dart';
import '../api/sse.dart';

/// Abre o canal de um dataset e chama `aoEvento` até o fim; termina sem erro quando `cancelado` completa e falha com
/// [ArchBoardProblem] na recusa do servidor ou na queda da rede.
typedef AbrirCanal =
    Future<void> Function(
      String dataset,
      String widgetId,
      void Function(EventoDoCanal) aoEvento, {
      String? ultimoId,
      required Future<void> cancelado,
    });

enum SituacaoDoCanal { conectando, conectado, reconectando, erro }

/// Estado de um canal, para o widget.
@immutable
class EstadoDoCanal {
  const EstadoDoCanal({
    this.situacao = SituacaoDoCanal.conectando,
    this.linhas = const [],
    this.amostrado = false,
    this.recebido = false,
    this.atualizadoEm,
    this.erro,
  });

  /// `conectando` até o primeiro estado do servidor; `erro` quando o servidor recusou o canal.
  final SituacaoDoCanal situacao;
  final List<Map<String, dynamic>> linhas;

  /// A última entrega foi amostrada (acima do limite de mensagens do tenant).
  final bool amostrado;

  /// Já recebeu o estado inicial (há dados para mostrar, mesmo que vazios).
  final bool recebido;
  final DateTime? atualizadoEm;
  final Object? erro;

  EstadoDoCanal copiar({
    SituacaoDoCanal? situacao,
    List<Map<String, dynamic>>? linhas,
    bool? amostrado,
    bool? recebido,
    DateTime? atualizadoEm,
    Object? erro,
    bool limparErro = false,
  }) => EstadoDoCanal(
    situacao: situacao ?? this.situacao,
    linhas: linhas ?? this.linhas,
    amostrado: amostrado ?? this.amostrado,
    recebido: recebido ?? this.recebido,
    atualizadoEm: atualizadoEm ?? this.atualizadoEm,
    erro: limparErro ? null : (erro ?? this.erro),
  );
}

class _Canal {
  _Canal(this.dataset, this.widgetId, this.espera);
  final String dataset;
  final String widgetId;
  var estado = const EstadoDoCanal();
  Completer<void> cancelar = Completer<void>();
  String? ultimoId;
  Duration espera;
  Timer? timer;
  var fechado = false;
}

/// Os canais de um visualizador. Avisa os ouvintes a cada mudança.
class CanaisDeTempoReal extends ChangeNotifier {
  CanaisDeTempoReal(
    this._abrir, {
    DateTime Function()? agora,
    this.esperaInicial = const Duration(seconds: 1),
    this.esperaMaxima = const Duration(seconds: 30),
    this.esperaDeRecusa = const Duration(seconds: 60),
  }) : _agora = agora ?? DateTime.now;

  final AbrirCanal _abrir;
  final DateTime Function() _agora;
  final Duration esperaInicial;
  final Duration esperaMaxima;

  /// Depois de uma recusa do servidor (limite, permissão), tenta de novo só bem mais tarde.
  final Duration esperaDeRecusa;

  final _canais = <String, _Canal>{};
  final _aoMensagem = <void Function(String dataset, List<Map<String, dynamic>> linhas)>{};
  var _descartado = false;

  EstadoDoCanal? estado(String dataset) => _canais[dataset]?.estado;

  /// Mensagens de cada entrega (nó `stream` do blueprint): em `append`, as linhas novas, na ordem em que chegaram; em
  /// `replace`, só a última linha, para um retrato inteiro não virar um disparo por linha.
  VoidCallback aoReceber(void Function(String dataset, List<Map<String, dynamic>> linhas) ouvinte) {
    _aoMensagem.add(ouvinte);
    return () => _aoMensagem.remove(ouvinte);
  }

  /// Passa a valer este conjunto de datasets (com o widget que identifica o canal no servidor).
  void sincronizar(Map<String, String> widgetPorDataset) {
    var mudou = false;
    for (final dataset in [..._canais.keys]) {
      if (!widgetPorDataset.containsKey(dataset)) {
        _fechar(_canais.remove(dataset)!);
        mudou = true;
      }
    }
    for (final MapEntry(key: dataset, value: widgetId) in widgetPorDataset.entries) {
      if (_canais.containsKey(dataset)) continue;
      final c = _Canal(dataset, widgetId, esperaInicial);
      _canais[dataset] = c;
      _conectar(c);
      mudou = true;
    }
    if (mudou) _avisar();
  }

  /// Fecha tudo (o visualizador saiu ou foi para segundo plano).
  void fecharTodos() {
    if (_canais.isEmpty) return;
    for (final c in _canais.values) {
      _fechar(c);
    }
    _canais.clear();
    _avisar();
  }

  void _fechar(_Canal c) {
    c.fechado = true;
    c.timer?.cancel();
    if (!c.cancelar.isCompleted) c.cancelar.complete();
  }

  void _conectar(_Canal c) {
    if (c.fechado || _descartado) return;
    final cancelar = Completer<void>();
    c.cancelar = cancelar;
    bool atual() => !c.fechado && identical(c.cancelar, cancelar);
    _abrir(
      c.dataset,
      c.widgetId,
      (e) {
        if (atual()) _evento(c, e);
      },
      ultimoId: c.ultimoId,
      cancelado: cancelar.future,
    ).then(
      (_) {
        if (atual()) _cair(c);
      },
      onError: (Object erro) {
        if (!atual()) return;
        final recusa = erro is ArchBoardProblem && erro.status >= 400;
        if (recusa) {
          _atualizar(c, c.estado.copiar(situacao: SituacaoDoCanal.erro, erro: erro));
          c.timer = Timer(esperaDeRecusa, () => _conectar(c));
        } else {
          _cair(c);
        }
      },
    );
  }

  /// Canal caiu (rede ou servidor fechou): mantém os dados, avisa e tenta de novo.
  void _cair(_Canal c) {
    _atualizar(c, c.estado.copiar(situacao: SituacaoDoCanal.reconectando));
    c.timer = Timer(c.espera, () => _conectar(c));
    final dobro = c.espera * 2;
    c.espera = dobro > esperaMaxima ? esperaMaxima : dobro;
  }

  void _evento(_Canal c, EventoDoCanal e) {
    if (e.evento == 'status') {
      final d = e.dados;
      final estado = d is Map ? d['state'] : null;
      if (estado == 'connected') c.espera = esperaInicial;
      // "limited" chega como status; a amostragem aparece pelo `sampled` da entrega seguinte.
      if (estado == 'connected' || estado == 'reconnecting') {
        _atualizar(
          c,
          c.estado.copiar(
            situacao: estado == 'connected' ? SituacaoDoCanal.conectado : SituacaoDoCanal.reconectando,
            limparErro: true,
          ),
        );
      }
      return;
    }
    if (e.evento != 'data') return;
    if (e.id != null) c.ultimoId = e.id;
    final d = e.dados is Map ? e.dados as Map : const {};
    final novas = [
      for (final l in (d['rows'] is List ? d['rows'] as List : const []))
        if (l is Map) Map<String, dynamic>.from(l),
    ];
    final janela = d['window'] is num && (d['window'] as num) > 0 ? (d['window'] as num).toInt() : 1;
    final append = d['mode'] == 'append';
    final todas = append && d['reset'] != true ? [...c.estado.linhas, ...novas] : novas;
    final linhas = todas.length > janela ? todas.sublist(todas.length - janela) : todas;
    // Dados chegando: o canal está de pé, mesmo que o estado do servidor ainda não tenha vindo (depois de uma recusa).
    final situacao = c.estado.situacao == SituacaoDoCanal.conectando || c.estado.situacao == SituacaoDoCanal.erro
        ? SituacaoDoCanal.conectado
        : c.estado.situacao;
    _atualizar(
      c,
      c.estado.copiar(
        situacao: situacao,
        linhas: List.unmodifiable(linhas),
        amostrado: d['sampled'] == true,
        recebido: true,
        atualizadoEm: _agora(),
        limparErro: true,
      ),
    );
    final mensagens = append ? novas : (novas.isEmpty ? const <Map<String, dynamic>>[] : [novas.last]);
    if (mensagens.isNotEmpty) {
      for (final l in [..._aoMensagem]) {
        l(c.dataset, mensagens);
      }
    }
  }

  void _atualizar(_Canal c, EstadoDoCanal estado) {
    c.estado = estado;
    _avisar();
  }

  void _avisar() {
    if (!_descartado) notifyListeners();
  }

  @override
  void dispose() {
    _descartado = true;
    for (final c in _canais.values) {
      _fechar(c);
    }
    _canais.clear();
    super.dispose();
  }
}
