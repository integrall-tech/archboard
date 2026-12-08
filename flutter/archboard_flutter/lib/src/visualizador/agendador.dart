/// Agendador de dados do visualizador (tarefa 2.6), como o do web: uma chamada `/data` por (dataset, parâmetros),
/// compartilhada pelos widgets que a usam, um por visualizador, nada global. Na atualização, os widgets continuam com os
/// dados anteriores até chegar a resposta nova.
library;

import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../api/problema.dart';
import '../api/tipos.dart';

Object? _canonico(Object? v) {
  if (v is List) return [for (final i in v) _canonico(i)];
  if (v is Map) {
    final chaves = v.keys.map((k) => '$k').toList()..sort();
    return {for (final k in chaves) k: _canonico(v[k])};
  }
  return v;
}

/// Dataset e parâmetros em JSON canônico (chaves ordenadas): os mesmos parâmetros em outra ordem dão a mesma chave.
String chaveDaChamada(String dataset, Map<String, Object?> params) => '$dataset\u0000${jsonEncode(_canonico(params))}';

/// Uma chamada de dados e os widgets que recebem o resultado; o primeiro identifica a chamada no servidor.
class ChamadaDeDados {
  ChamadaDeDados(this.chave, this.dataset, this.params, this.widgetIds);
  final String chave;
  final String dataset;
  final Map<String, Object?> params;
  final List<String> widgetIds;
}

/// O que um widget pede: o dataset e os parâmetros já resolvidos.
typedef LigacaoDeDados = ({String widgetId, String dataset, Map<String, Object?> params});

/// Junta os widgets pela chave da chamada.
List<ChamadaDeDados> planejarChamadas(Iterable<LigacaoDeDados> ligacoes) {
  final chamadas = <String, ChamadaDeDados>{};
  for (final l in ligacoes) {
    final chave = chaveDaChamada(l.dataset, l.params);
    final existente = chamadas[chave];
    if (existente != null) {
      existente.widgetIds.add(l.widgetId);
    } else {
      chamadas[chave] = ChamadaDeDados(chave, l.dataset, l.params, [l.widgetId]);
    }
  }
  return chamadas.values.toList();
}

/// O estado de uma chamada.
sealed class EstadoDaChamada {
  const EstadoDaChamada();
}

class Carregando extends EstadoDaChamada {
  const Carregando();
}

class Carregado extends EstadoDaChamada {
  const Carregado(this.resposta, this.atualizadoEm, {this.atualizando = false, this.antigo = false});
  final DataResponse resposta;
  final DateTime atualizadoEm;

  /// Há uma resposta nova a caminho; a atual continua na tela.
  final bool atualizando;

  /// Veio do cache do aparelho, sem conexão (tarefa 5.3).
  final bool antigo;
}

class ComErro extends EstadoDaChamada {
  const ComErro(this.erro, this.atualizadoEm);
  final Object erro;
  final DateTime atualizadoEm;
}

typedef BuscarChamada = Future<DataResponse> Function(ChamadaDeDados chamada);

/// O agendador de um visualizador. Avisa os ouvintes a cada mudança.
class AgendadorDeDados extends ChangeNotifier {
  AgendadorDeDados(this._buscar, {DateTime Function()? agora}) : _agora = agora ?? DateTime.now;

  final BuscarChamada _buscar;
  final DateTime Function() _agora;
  Map<String, ChamadaDeDados> _chamadas = {};
  final _estados = <String, EstadoDaChamada>{};

  /// Geração de cada chamada em curso: a resposta de uma geração substituída não vale mais.
  final _emCurso = <String, int>{};
  var _geracao = 0;
  var _descartado = false;

  EstadoDaChamada? estado(String chave) => _estados[chave];

  /// Passa a valer este conjunto de chamadas: busca as novas e esquece as que saíram.
  void sincronizar(List<ChamadaDeDados> chamadas) {
    final proximas = {for (final c in chamadas) c.chave: c};
    var mudou = false;
    for (final chave in _chamadas.keys) {
      if (!proximas.containsKey(chave)) {
        _emCurso.remove(chave);
        _estados.remove(chave);
        mudou = true;
      }
    }
    _chamadas = proximas;
    for (final c in chamadas) {
      if (!_estados.containsKey(c.chave)) {
        _iniciar(c);
        mudou = true;
      }
    }
    if (mudou) _avisar();
  }

  /// Busca tudo de novo, uma vez por chamada; as que já estão em curso seguem.
  void atualizar() {
    for (final c in _chamadas.values) {
      if (!_emCurso.containsKey(c.chave)) _iniciar(c);
    }
    _avisar();
  }

  void tentarDeNovo(String chave) {
    final c = _chamadas[chave];
    if (c != null && !_emCurso.containsKey(chave)) {
      _iniciar(c);
      _avisar();
    }
  }

  /// Alguma chamada mostra resultado antigo (sem conexão ou guardado no aparelho).
  bool get temAntigo => _estados.values.any((e) => e is Carregado && e.antigo);

  /// Põe um resultado guardado no aparelho como estado da chamada, marcado como antigo (tarefa 5.3).
  void usarGuardado(String chave, DataResponse resposta, DateTime atualizadoEm) {
    if (_estados[chave] is Carregado) return;
    _estados[chave] = Carregado(resposta, atualizadoEm, antigo: true);
    _avisar();
  }

  void _iniciar(ChamadaDeDados c) {
    final geracao = ++_geracao;
    _emCurso[c.chave] = geracao;
    final anterior = _estados[c.chave];
    _estados[c.chave] = anterior is Carregado
        ? Carregado(anterior.resposta, anterior.atualizadoEm, atualizando: true, antigo: anterior.antigo)
        : const Carregando();
    _buscar(c).then(
      (r) => _concluir(c.chave, geracao, Carregado(r, _agora())),
      onError: (Object e) {
        // Sem conexão (status 0) com um resultado na tela: fica ele, marcado como antigo. Recusa do servidor é erro.
        final atual = _estados[c.chave];
        final semConexao = e is ArchBoardProblem && e.status == 0;
        _concluir(c.chave, geracao,
            semConexao && atual is Carregado
                ? Carregado(atual.resposta, atual.atualizadoEm, antigo: true)
                : ComErro(e, _agora()));
      },
    );
  }

  void _concluir(String chave, int geracao, EstadoDaChamada estado) {
    if (_descartado || _emCurso[chave] != geracao) return;
    _emCurso.remove(chave);
    _estados[chave] = estado;
    _avisar();
  }

  void _avisar() {
    if (!_descartado) notifyListeners();
  }

  @override
  void dispose() {
    _descartado = true;
    super.dispose();
  }
}
