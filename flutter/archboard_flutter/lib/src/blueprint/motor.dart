/// Motor de execução do blueprint no visualizador Flutter (tarefa 4.4; RFC-004, seção 1.3). Porte do motor do
/// visualizador web (`web/archboard-react/src/blueprint/motor.ts`), com o mesmo resultado.
///
/// Não conhece o visualizador: recebe disparos (evento de widget, tique de temporizador, mensagem de tempo real, popup
/// fechado), percorre o grafo em largura e pede os efeitos por [EfeitosDoMotor]. Cada entrega de valor a uma porta de
/// entrada é um passo; um disparo que passa de `blueprint.max-steps` para ali, e o painel continua utilizável.
library;

import 'dart:async';
import 'dart:collection';
import 'dart:convert';

import '../modelo/painel.g.dart';
import 'expressoes.dart';

/// Pedido de navegação de um nó `navigate`, entregue ao app (`aoNavegar`); quem navega é ele (tarefa 4.5).
sealed class PedidoDeNavegacao {
  const PedidoDeNavegacao();
}

/// Rota do app, declarada no tenant em `blueprint.navigate-routes`, com os parâmetros calculados pelas expressões.
class NavegarParaRota extends PedidoDeNavegacao {
  const NavegarParaRota(this.rota, this.parametros);
  final String rota;
  final Map<String, Object?> parametros;

  @override
  String toString() => 'rota $rota $parametros';
}

/// Outro painel publicado, pelo slot, com as variáveis calculadas.
class NavegarParaPainel extends PedidoDeNavegacao {
  const NavegarParaPainel(this.slot, this.variaveis);
  final String slot;
  final Map<String, Object?> variaveis;

  @override
  String toString() => 'painel $slot $variaveis';
}

/// Popup a abrir: grupo do painel (`popupOnly`) ou outro painel publicado por slot.
sealed class PedidoDePopup {
  const PedidoDePopup(this.noId);

  /// O nó `popup` que abriu; fechar o popup emite `closed` nele.
  final String noId;
}

class PopupDeGrupo extends PedidoDePopup {
  const PopupDeGrupo(super.noId, this.widgetId);
  final String widgetId;
}

class PopupDePainel extends PedidoDePopup {
  const PopupDePainel(super.noId, this.slot, this.variaveis);
  final String slot;
  final Map<String, Object?> variaveis;
}

/// Linha de diagnóstico: passo, erro de expressão (com o motivo da referência) ou limite de passos.
class RegistroDoMotor {
  const RegistroDoMotor(this.tipo, this.disparo, this.no, {this.porta, this.valor, this.motivo, this.posicao, this.limite});

  /// `step`, `error` ou `limit`, como no visualizador web.
  final String tipo;
  final int disparo;
  final String no;
  final String? porta;
  final Object? valor;
  final String? motivo;
  final int? posicao;
  final int? limite;
}

/// O que o visualizador faz quando o grafo pede.
abstract interface class EfeitosDoMotor {
  /// Variáveis globais atuais.
  Map<String, Object?> variaveis();
  void definirVariavel(String chave, Object? valor);

  /// Ação de widget; `recarregar` busca de novo os dados dele.
  void acaoDeWidget(String widgetId, String acao, Object? valor);

  /// `show`, `hide` ou `toggle`.
  void visibilidade(List<String> widgetIds, String modo);
  void abrirPopup(PedidoDePopup pedido);
  void fecharPopup(String noId);
  void navegar(PedidoDeNavegacao pedido);
  void registrar(RegistroDoMotor registro);
}

/// Passos por disparo quando o parâmetro do tenant não chega (RFC-005: `blueprint.max-steps`).
const passosPadrao = 200;

/// Relógio dos temporizadores; nos testes, um falso.
typedef IniciarTemporizador = Object Function(void Function() aoTique, Duration intervalo);
typedef PararTemporizador = void Function(Object temporizador);

typedef _Pendente = ({String no, String porta, Object? valor});
typedef _Ponta = ({String no, String porta});

/// Ligação "nó:porta"; formato inválido é nulo.
({String no, String porta})? dividirPonta(String ponta) {
  final i = ponta.indexOf(':');
  if (i <= 0 || i == ponta.length - 1 || ponta.indexOf(':', i + 1) >= 0) return null;
  return (no: ponta.substring(0, i), porta: ponta.substring(i + 1));
}

/// O valor como a linguagem o vê: só JSON (nulo, número, texto, booleano, lista e mapa); o resto vira nulo.
Object? paraValor(Object? v) {
  if (v == null) return null;
  try {
    return jsonDecode(jsonEncode(v));
  } on Object {
    return null;
  }
}

class _LimiteAtingido implements Exception {}

class MotorDoBlueprint {
  MotorDoBlueprint(
    Dashboard painel,
    this._efeitos, {
    this.passos = passosPadrao,
    this.limites = limitesPadrao,
    IniciarTemporizador? iniciar,
    PararTemporizador? parar,
  })  : _iniciar = iniciar ?? ((f, d) => Timer.periodic(d, (_) => f())),
        _parar = parar ?? ((t) => (t as Timer).cancel()) {
    for (final n in painel.blueprint?.nodes ?? const <BlueprintNode>[]) {
      _nos[n.id] = n;
    }
    final ligacoes = painel.blueprint?.edges ?? const <BlueprintEdge>[];
    for (final e in ligacoes) {
      final a = dividirPonta(e.from);
      final b = dividirPonta(e.to);
      if (a == null || b == null || !_nos.containsKey(a.no) || !_nos.containsKey(b.no)) continue;
      (_saidas['${a.no}:${a.porta}'] ??= []).add(b);
    }
    // Temporizador sem nada ligado a `start` começa com o painel; com `start` ligado, espera o sinal.
    final comInicio = {
      for (final e in ligacoes)
        if (dividirPonta(e.to) case final b? when b.porta == 'start') b.no,
    };
    for (final n in _nos.values) {
      if (n.kind == 'timer' && !comInicio.contains(n.id)) _iniciarTemporizador(n);
    }
  }

  final EfeitosDoMotor _efeitos;

  /// `blueprint.max-steps`.
  final int passos;
  final Limites limites;
  final IniciarTemporizador _iniciar;
  final PararTemporizador _parar;

  final _nos = <String, BlueprintNode>{};

  /// "nó:porta" de saída → entradas ligadas.
  final _saidas = <String, List<_Ponta>>{};
  final _compiladas = <String, Object>{};
  final _rodando = <String, Object>{};
  var _disparo = 0;
  var _encerrado = false;

  /// Evento de um widget: dispara as saídas de mesmo nome dos nós `widget` que apontam para ele.
  void eventoDeWidget(String widgetId, String evento, [Object? valor]) {
    final origens = _nos.values.where((n) => n.kind == 'widget' && n.ref == widgetId);
    if (origens.isNotEmpty) _rodar([for (final n in origens) (no: n.id, porta: evento)], paraValor(valor));
  }

  /// Mensagem de tempo real do widget: os nós `stream` que apontam para ele emitem `message`.
  void mensagemDeTempoReal(String widgetId, Object? linha) {
    final origens = _nos.values.where((n) => n.kind == 'stream' && n.ref == widgetId);
    if (origens.isNotEmpty) _rodar([for (final n in origens) (no: n.id, porta: 'message')], paraValor(linha));
  }

  /// O popup aberto pelo nó fechou: emite `closed`.
  void popupFechado(String noId) {
    if (_nos[noId]?.kind == 'popup') _rodar([(no: noId, porta: 'closed')], null);
  }

  /// Para os temporizadores; o motor não dispara mais.
  void encerrar() {
    _encerrado = true;
    for (final t in _rodando.values) {
      _parar(t);
    }
    _rodando.clear();
  }

  // -------------------------------------------------------------------------------------------------------------

  void _iniciarTemporizador(BlueprintNode n) {
    if (_rodando.containsKey(n.id) || _encerrado) return;
    final segundos = (n.intervalSeconds ?? 60) < 1 ? 1 : (n.intervalSeconds ?? 60);
    _rodando[n.id] = _iniciar(() => _rodar([(no: n.id, porta: 'tick')], null), Duration(seconds: segundos));
  }

  void _pararTemporizador(String id) {
    final t = _rodando.remove(id);
    if (t != null) _parar(t);
  }

  /// Um disparo: as saídas iniciais e tudo o que elas alcançam, em largura, até `passos` passos.
  void _rodar(List<_Ponta> saidas, Object? valor) {
    if (_encerrado) return;
    final disparo = ++_disparo;
    final fila = Queue<_Pendente>();
    for (final o in saidas) {
      _emitir(fila, o.no, o.porta, valor);
    }
    var dados = 0; // passos deste disparo
    try {
      while (fila.isNotEmpty) {
        final p = fila.removeFirst();
        if (++dados > passos) {
          _efeitos.registrar(RegistroDoMotor('limit', disparo, p.no, limite: passos));
          throw _LimiteAtingido();
        }
        _efeitos.registrar(RegistroDoMotor('step', disparo, p.no, porta: p.porta, valor: p.valor));
        _entregar(fila, disparo, p);
      }
    } on _LimiteAtingido {
      // O disparo para aqui; o painel segue.
    }
  }

  void _emitir(Queue<_Pendente> fila, String no, String porta, Object? valor) {
    for (final para in _saidas['$no:$porta'] ?? const <_Ponta>[]) {
      fila.add((no: para.no, porta: para.porta, valor: valor));
    }
  }

  /// Avalia a expressão do nó; erro vai ao registro e interrompe só aquele ramo.
  ({bool ok, Object? valor}) _avaliar(int disparo, String no, String texto, Object? valor) {
    final c = _compiladas.putIfAbsent(texto, () {
      try {
        return compilar(texto, limites);
      } on ErroDeExpressao catch (e) {
        return e;
      }
    });
    if (c is ErroDeExpressao) {
      _efeitos.registrar(RegistroDoMotor('error', disparo, no, motivo: c.motivo, posicao: c.posicao));
      return (ok: false, valor: null);
    }
    try {
      return (
        ok: true,
        valor: (c as Expressao).avaliar(valor: valor, variaveis: _efeitos.variaveis(), limites: limites),
      );
    } on ErroDeExpressao catch (e) {
      _efeitos.registrar(RegistroDoMotor('error', disparo, no, motivo: e.motivo, posicao: e.posicao));
      return (ok: false, valor: null);
    }
  }

  Map<String, Object?>? _avaliarMapa(int disparo, String no, Map<String, String>? mapa, Object? valor) {
    final out = <String, Object?>{};
    for (final MapEntry(:key, :value) in (mapa ?? const <String, String>{}).entries) {
      final r = _avaliar(disparo, no, value, valor);
      if (!r.ok) return null;
      out[key] = r.valor;
    }
    return out;
  }

  void _entregar(Queue<_Pendente> fila, int disparo, _Pendente p) {
    final n = _nos[p.no];
    if (n == null) return;
    switch (n.kind) {
      case 'widget':
        if (n.ref != null) _efeitos.acaoDeWidget(n.ref!, p.porta, p.valor);
      case 'condition':
        final r = _avaliar(disparo, n.id, n.expr ?? '', p.valor);
        // Segue por `true` só com resultado exatamente verdadeiro; o valor que segue é o que chegou.
        if (r.ok) _emitir(fila, n.id, r.valor == true ? 'true' : 'false', p.valor);
      case 'transform':
        final r = _avaliar(disparo, n.id, n.expr ?? '', p.valor);
        if (r.ok) _emitir(fila, n.id, 'out', r.valor);
      case 'variable':
        var valor = p.valor;
        if (n.expr != null && n.expr!.isNotEmpty) {
          final r = _avaliar(disparo, n.id, n.expr!, p.valor);
          if (!r.ok) return;
          valor = r.valor;
        }
        if (n.key != null) _efeitos.definirVariavel(n.key!, valor);
        _emitir(fila, n.id, 'changed', valor);
      case 'timer':
        if (p.porta == 'start') {
          _iniciarTemporizador(n);
        } else if (p.porta == 'stop') {
          _pararTemporizador(n.id);
        }
      case 'visibility':
        if (const {'show', 'hide', 'toggle'}.contains(p.porta)) _efeitos.visibilidade(n.targets ?? const [], p.porta);
      case 'popup':
        if (p.porta == 'close') {
          _efeitos.fecharPopup(n.id);
          return;
        }
        final t = n.target;
        if (p.porta != 'open' || t == null) return;
        if (t.type == 'group' && t.ref != null) {
          _efeitos.abrirPopup(PopupDeGrupo(n.id, t.ref!));
        } else if (t.type == 'dashboard' && t.slot != null) {
          final variaveis = _avaliarMapa(disparo, n.id, t.variables, p.valor);
          if (variaveis != null) _efeitos.abrirPopup(PopupDePainel(n.id, t.slot!, variaveis));
        }
      case 'navigate':
        final t = n.target;
        if (p.porta != 'go' || t == null) return;
        if (t.type == 'route' && t.route != null) {
          final parametros = _avaliarMapa(disparo, n.id, t.params, p.valor);
          if (parametros != null) _efeitos.navegar(NavegarParaRota(t.route!, parametros));
        } else if (t.type == 'dashboard' && t.slot != null) {
          final variaveis = _avaliarMapa(disparo, n.id, t.variables, p.valor);
          if (variaveis != null) _efeitos.navegar(NavegarParaPainel(t.slot!, variaveis));
        }
      default:
        // `stream` não tem entrada; tipo desconhecido não faz nada.
        return;
    }
  }
}
