import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/blueprint/motor.dart';
import 'package:flutter_test/flutter_test.dart';

/// Motor do blueprint (tarefa 4.4; RFC-004, seção 1.3): os mesmos casos do motor web (`motor.test.ts`).
Dashboard painel(List<Map<String, Object?>> nos, List<(String, String)> ligacoes) => Dashboard.fromJson({
      'schemaVersion': 1,
      'name': 'P',
      'layout': {'mode': 'grid', 'columns': 24, 'rowHeight': 16, 'gap': 8},
      'widgets': <Object>[],
      'blueprint': {
        'nodes': nos,
        'edges': [
          for (final (de, para) in ligacoes) {'from': de, 'to': para},
        ],
      },
    });

Map<String, Object?> no(String id, String kind, [Map<String, Object?> extra = const {}]) =>
    {'id': id, 'kind': kind, 'x': 0, 'y': 0, ...extra};

Object? emMapa(Object? pedido) => switch (pedido) {
      PopupDeGrupo(:final noId, :final widgetId) => {'kind': 'group', 'nodeId': noId, 'widgetId': widgetId},
      PopupDePainel(:final noId, :final slot, :final variaveis) => {
          'kind': 'dashboard', 'nodeId': noId, 'slot': slot, 'variables': variaveis},
      NavegarParaRota(:final rota, :final parametros) => {'kind': 'route', 'route': rota, 'params': parametros},
      NavegarParaPainel(:final slot, :final variaveis) => {'kind': 'dashboard', 'slot': slot, 'variables': variaveis},
      _ => pedido,
    };

/// Efeitos que só registram; relógio falso que dispara à mão.
class Montado implements EfeitosDoMotor {
  Montado(Dashboard doc, {int passos = 200, Map<String, Object?> vars = const {}}) : vars = {...vars} {
    motor = MotorDoBlueprint(doc, this, passos: passos, iniciar: (f, d) {
      final h = proximo++;
      relogios[h] = (fn: f, ms: d.inMilliseconds);
      return h;
    }, parar: (h) => relogios.remove(h));
  }

  late final MotorDoBlueprint motor;
  final chamadas = <List<Object?>>[];
  final log = <RegistroDoMotor>[];
  final Map<String, Object?> vars;
  final relogios = <Object, ({void Function() fn, int ms})>{};
  var proximo = 1;

  @override
  Map<String, Object?> variaveis() => vars;
  @override
  void definirVariavel(String chave, Object? valor) {
    vars[chave] = valor;
    chamadas.add(['setVariable', chave, valor]);
  }

  @override
  void acaoDeWidget(String widgetId, String acao, Object? valor) => chamadas.add(['widgetAction', widgetId, acao, valor]);
  @override
  void visibilidade(List<String> widgetIds, String modo) => chamadas.add(['visibility', widgetIds, modo]);
  @override
  void abrirPopup(PedidoDePopup pedido) => chamadas.add(['openPopup', emMapa(pedido)]);
  @override
  void fecharPopup(String noId) => chamadas.add(['closePopup', noId]);
  @override
  void navegar(PedidoDeNavegacao pedido) => chamadas.add(['navigate', emMapa(pedido)]);
  @override
  void registrar(RegistroDoMotor registro) => log.add(registro);
}

void main() {
  group('motor do blueprint', () {
    test('evento de widget passa pela condição e abre o popup só com resultado verdadeiro', () {
      final m = Montado(painel([
        no('n1', 'widget', {'ref': 'w7'}),
        no('n2', 'condition', {'expr': 'valor.total > 100000'}),
        no('n3', 'popup', {
          'target': {
            'type': 'dashboard',
            'slot': 'detalhe',
            'variables': {'vendedor': 'valor.vendedor'},
          },
        }),
        no('n4', 'variable', {'key': 'vendedor', 'expr': 'valor.vendedor'}),
      ], [('n1:select', 'n2:in'), ('n2:true', 'n3:open'), ('n2:false', 'n4:set')]));
      m.motor.eventoDeWidget('w7', 'select', {'vendedor': 'Ana', 'total': 150000});
      expect(m.chamadas, [
        ['openPopup', {'kind': 'dashboard', 'nodeId': 'n3', 'slot': 'detalhe', 'variables': {'vendedor': 'Ana'}}],
      ]);
      m.motor.eventoDeWidget('w7', 'select', {'vendedor': 'Bia', 'total': 10});
      expect(m.chamadas.last, ['setVariable', 'vendedor', 'Bia']);
      m.motor.eventoDeWidget('w1', 'select', {});
      m.motor.eventoDeWidget('w7', 'hover', {});
      expect(m.chamadas, hasLength(2));
    });

    test('condição segue por true só com verdadeiro exato; texto "true" vai por false', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('c', 'condition', {'expr': 'valor'}),
        no('t', 'visibility', {'targets': ['x']}),
        no('f', 'visibility', {'targets': ['y']}),
      ], [('a:e', 'c:in'), ('c:true', 't:show'), ('c:false', 'f:hide')]));
      m.motor.eventoDeWidget('w', 'e', true);
      m.motor.eventoDeWidget('w', 'e', 'true');
      expect(m.chamadas, [
        ['visibility', ['x'], 'show'],
        ['visibility', ['y'], 'hide'],
      ]);
    });

    test('transformar entrega o resultado; variável sem expressão grava o recebido e emite changed', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('t', 'transform', {'expr': 'maiusculas(valor.nome)'}),
        no('v', 'variable', {'key': 'nome'}),
        no('b', 'widget', {'ref': 'w2'}),
      ], [('a:e', 't:in'), ('t:out', 'v:set'), ('v:changed', 'b:destacar')]));
      m.motor.eventoDeWidget('w', 'e', {'nome': 'sul'});
      expect(m.chamadas, [
        ['setVariable', 'nome', 'SUL'],
        ['widgetAction', 'w2', 'destacar', 'SUL'],
      ]);
    });

    test('a expressão enxerga as variáveis globais', () {
      final m = Montado(
          painel([
            no('a', 'widget', {'ref': 'w'}),
            no('c', 'condition', {'expr': 'variaveis.filial == "mga"'}),
            no('b', 'widget', {'ref': 'k'}),
          ], [('a:e', 'c:in'), ('c:true', 'b:recarregar')]),
          vars: {'filial': 'mga'});
      m.motor.eventoDeWidget('w', 'e');
      expect(m.chamadas, [
        ['widgetAction', 'k', 'recarregar', null],
      ]);
    });

    test('temporizador sem start ligado começa com o painel; start e stop controlam o outro', () {
      final m = Montado(painel([
        no('t1', 'timer', {'intervalSeconds': 60}),
        no('k', 'widget', {'ref': 'kpi'}),
        no('t2', 'timer', {'intervalSeconds': 30}),
        no('a', 'widget', {'ref': 'botao'}),
      ], [('t1:tick', 'k:recarregar'), ('a:click', 't2:start'), ('a:change', 't2:stop'), ('t2:tick', 'k:recarregar')]));
      expect(m.relogios.values.map((r) => r.ms), [60000]);
      m.relogios.values.first.fn();
      expect(m.chamadas, [
        ['widgetAction', 'kpi', 'recarregar', null],
      ]);
      m.motor.eventoDeWidget('botao', 'click');
      expect(m.relogios.values.map((r) => r.ms), [60000, 30000]);
      m.motor.eventoDeWidget('botao', 'change');
      expect(m.relogios, hasLength(1));
      m.motor.encerrar();
      expect(m.relogios, isEmpty);
    });

    test('para o disparo que passa do limite de passos e continua utilizável', () {
      final nos = [
        no('a', 'widget', {'ref': 'w'}),
        for (var i = 0; i < 10; i++) no('t$i', 'transform', {'expr': 'valor + 1'}),
        no('fim', 'variable', {'key': 'x'}),
      ];
      final ligs = [('a:e', 't0:in'), for (var i = 0; i < 9; i++) ('t$i:out', 't${i + 1}:in'), ('t9:out', 'fim:set')];
      final m = Montado(painel(nos, ligs), passos: 5);
      m.motor.eventoDeWidget('w', 'e', 0);
      expect(m.chamadas, isEmpty);
      final limites = m.log.where((l) => l.tipo == 'limit').toList();
      expect([for (final l in limites) (l.disparo, l.no, l.limite)], [(1, 't5', 5)]);
      final curto = Montado(painel(nos, ligs), passos: 11);
      curto.motor.eventoDeWidget('w', 'e', 0);
      expect(curto.chamadas, [
        ['setVariable', 'x', 10],
      ]);
    });

    test('erro de execução vai ao registro e interrompe só aquele ramo', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('t', 'transform', {'expr': 'valor / 0'}),
        no('v', 'variable', {'key': 'ok'}),
      ], [('a:e', 't:in'), ('a:e', 'v:set')]));
      m.motor.eventoDeWidget('w', 'e', 3);
      final erro = m.log.firstWhere((l) => l.tipo == 'error');
      expect((erro.no, erro.motivo), ('t', 'divisao-por-zero'));
      expect(m.chamadas, [
        ['setVariable', 'ok', 3],
      ]);
    });

    test('cada passo vai ao registro com nó, porta e valor', () {
      final m = Montado(painel([no('a', 'widget', {'ref': 'w'}), no('v', 'variable', {'key': 'k'})], [('a:e', 'v:set')]));
      m.motor.eventoDeWidget('w', 'e', 7);
      expect([for (final l in m.log) (l.tipo, l.disparo, l.no, l.porta, l.valor)], [('step', 1, 'v', 'set', 7)]);
    });

    test('ligação mal formada ou para nó inexistente é ignorada', () {
      final m = Montado(painel([no('a', 'widget', {'ref': 'w'}), no('v', 'variable', {'key': 'k'})],
          [('a:e', 'v'), ('a:e', 'x:set'), ('a:e:z', 'v:set'), ('a:e', 'v:set')]));
      m.motor.eventoDeWidget('w', 'e', 1);
      expect(m.chamadas, [
        ['setVariable', 'k', 1],
      ]);
    });
  });

  group('um teste por tipo de nó', () {
    test('widget', () {
      final m = Montado(painel([no('a', 'widget', {'ref': 'w'}), no('b', 'widget', {'ref': 'x'})], [('a:e', 'b:recarregar')]));
      m.motor.eventoDeWidget('outro', 'e', 1);
      expect(m.chamadas, isEmpty);
      m.motor.eventoDeWidget('w', 'e', {'id': 1});
      expect(m.chamadas, [
        ['widgetAction', 'x', 'recarregar', {'id': 1}],
      ]);
    });

    test('condition', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('c', 'condition', {'expr': 'valor > 10'}),
        no('t', 'variable', {'key': 'sim'}),
        no('f', 'variable', {'key': 'nao'}),
      ], [('a:e', 'c:in'), ('c:true', 't:set'), ('c:false', 'f:set')]));
      m.motor.eventoDeWidget('w', 'e', 11);
      m.motor.eventoDeWidget('w', 'e', 3);
      expect(m.chamadas, [
        ['setVariable', 'sim', 11],
        ['setVariable', 'nao', 3],
      ]);
    });

    test('transform', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('t', 'transform', {'expr': 'valor.total * 2'}),
        no('v', 'variable', {'key': 'dobro'}),
      ], [('a:e', 't:in'), ('t:out', 'v:set')]));
      m.motor.eventoDeWidget('w', 'e', {'total': 21});
      expect(m.chamadas, [
        ['setVariable', 'dobro', 42],
      ]);
    });

    test('variable', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('v', 'variable', {'key': 'filial', 'expr': 'maiusculas(valor)'}),
        no('d', 'variable', {'key': 'eco'}),
      ], [('a:e', 'v:set'), ('v:changed', 'd:set')]));
      m.motor.eventoDeWidget('w', 'e', 'mga');
      expect(m.chamadas, [
        ['setVariable', 'filial', 'MGA'],
        ['setVariable', 'eco', 'MGA'],
      ]);
    });

    test('timer', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('b', 'widget', {'ref': 'p'}),
        no('t', 'timer', {'intervalSeconds': 30}),
        no('k', 'widget', {'ref': 'x'}),
      ], [('a:e', 't:start'), ('b:e', 't:stop'), ('t:tick', 'k:recarregar')]));
      expect(m.relogios, isEmpty);
      m.motor.eventoDeWidget('w', 'e');
      expect(m.relogios.values.map((r) => r.ms), [30000]);
      m.relogios.values.first.fn();
      expect(m.chamadas, [
        ['widgetAction', 'x', 'recarregar', null],
      ]);
      m.motor.eventoDeWidget('p', 'e');
      expect(m.relogios, isEmpty);
    });

    test('visibility', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('v', 'visibility', {'targets': ['x', 'y']}),
      ], [('a:show', 'v:show'), ('a:hide', 'v:hide'), ('a:toggle', 'v:toggle')]));
      for (final e in ['show', 'hide', 'toggle']) {
        m.motor.eventoDeWidget('w', e);
      }
      expect(m.chamadas, [
        ['visibility', ['x', 'y'], 'show'],
        ['visibility', ['x', 'y'], 'hide'],
        ['visibility', ['x', 'y'], 'toggle'],
      ]);
    });

    test('popup', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('p', 'popup', {
          'target': {'type': 'group', 'ref': 'g'},
        }),
        no('d', 'popup', {
          'target': {
            'type': 'dashboard',
            'slot': 'detalhe',
            'variables': {'id': 'valor.id'},
          },
        }),
        no('v', 'variable', {'key': 'fechou'}),
      ], [('a:abrir', 'p:open'), ('a:abrir', 'd:open'), ('a:fechar', 'p:close'), ('p:closed', 'v:set')]));
      m.motor.eventoDeWidget('w', 'abrir', {'id': 7});
      m.motor.eventoDeWidget('w', 'fechar');
      m.motor.popupFechado('p');
      expect(m.chamadas, [
        ['openPopup', {'kind': 'group', 'nodeId': 'p', 'widgetId': 'g'}],
        ['openPopup', {'kind': 'dashboard', 'nodeId': 'd', 'slot': 'detalhe', 'variables': {'id': 7}}],
        ['closePopup', 'p'],
        ['setVariable', 'fechou', null],
      ]);
    });

    test('navigate', () {
      final m = Montado(painel([
        no('a', 'widget', {'ref': 'w'}),
        no('r', 'navigate', {
          'target': {
            'type': 'route',
            'route': 'clientes',
            'params': {'id': 'valor.id'},
          },
        }),
        no('d', 'navigate', {
          'target': {
            'type': 'dashboard',
            'slot': 'home',
            'variables': {'filial': '"mga"'},
          },
        }),
      ], [('a:e', 'r:go'), ('a:e', 'd:go')]));
      m.motor.eventoDeWidget('w', 'e', {'id': 9});
      expect(m.chamadas, [
        ['navigate', {'kind': 'route', 'route': 'clientes', 'params': {'id': 9}}],
        ['navigate', {'kind': 'dashboard', 'slot': 'home', 'variables': {'filial': 'mga'}}],
      ]);
    });

    test('stream', () {
      final m = Montado(painel([
        no('s', 'stream', {'ref': 'w'}),
        no('v', 'variable', {'key': 'ultimo', 'expr': 'valor.pedidos'}),
      ], [('s:message', 'v:set')]));
      m.motor.mensagemDeTempoReal('outro', {'pedidos': 1});
      m.motor.mensagemDeTempoReal('w', {'pedidos': 3415});
      expect(m.chamadas, [
        ['setVariable', 'ultimo', 3415],
      ]);
    });
  });
}
