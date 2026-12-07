import 'dart:async';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/api/sse.dart';
import 'package:archboard_flutter/src/visualizador/tempo_real.dart';
import 'package:flutter_test/flutter_test.dart';

/// Canais de tempo real (tarefas 5.1 e 5.2): `replace`, `append` com janela, reconexão com `Last-Event-ID` e recusa.
/// Um canal aberto pelo teste: o teste entrega eventos e decide como termina.
class Aberto {
  Aberto(this.dataset, this.widgetId, this.aoEvento, this.ultimoId, this.cancelado);
  final String dataset;
  final String widgetId;
  final void Function(EventoDoCanal) aoEvento;
  final String? ultimoId;
  final Future<void> cancelado;
  final fim = Completer<void>();
  var cancelou = false;

  void dados(Map<String, Object?> d, {String? id}) => aoEvento(EventoDoCanal(id: id, evento: 'data', dados: d));
  void status(String s) => aoEvento(EventoDoCanal(evento: 'status', dados: {'state': s}));
}

void main() {
  ({CanaisDeTempoReal canais, List<Aberto> abertos}) montar() {
    final abertos = <Aberto>[];
    final canais = CanaisDeTempoReal(
      (dataset, widgetId, aoEvento, {ultimoId, required cancelado}) {
        final a = Aberto(dataset, widgetId, aoEvento, ultimoId, cancelado);
        cancelado.then((_) {
          a.cancelou = true;
          if (!a.fim.isCompleted) a.fim.complete();
        });
        abertos.add(a);
        return a.fim.future;
      },
      agora: () => DateTime(2026, 12, 7, 10),
      esperaInicial: const Duration(milliseconds: 10),
      esperaMaxima: const Duration(milliseconds: 40),
      esperaDeRecusa: const Duration(milliseconds: 100),
    );
    addTearDown(canais.dispose);
    return (canais: canais, abertos: abertos);
  }

  Future<void> esperar(int ms) => Future<void>.delayed(Duration(milliseconds: ms));

  test('replace troca os dados; o estado começa conectando e vira conectado', () {
    final m = montar();
    m.canais.sincronizar({'linha': 'w1'});
    expect(m.canais.estado('linha')!.situacao, SituacaoDoCanal.conectando);
    expect(m.abertos.single.widgetId, 'w1');

    final a = m.abertos.single;
    a.status('connected');
    a.dados({
      'mode': 'replace',
      'rows': [
        {'v': 1},
        {'v': 2},
      ],
    });
    a.dados({
      'mode': 'replace',
      'rows': [
        {'v': 3},
      ],
    });
    final e = m.canais.estado('linha')!;
    expect(e.situacao, SituacaoDoCanal.conectado);
    expect(e.recebido, isTrue);
    expect(e.linhas, [
      {'v': 3},
    ]);
    expect(e.atualizadoEm, DateTime(2026, 12, 7, 10));
  });

  test('append acrescenta e guarda no máximo window linhas; reset recomeça', () {
    final m = montar();
    m.canais.sincronizar({'linha': 'w1'});
    final a = m.abertos.single;
    a.dados({
      'mode': 'append',
      'window': 3,
      'rows': [
        {'v': 1},
        {'v': 2},
      ],
    });
    a.dados({
      'mode': 'append',
      'window': 3,
      'rows': [
        {'v': 3},
        {'v': 4},
      ],
    });
    expect(m.canais.estado('linha')!.linhas.map((l) => l['v']), [2, 3, 4]);
    a.dados({
      'mode': 'append',
      'window': 3,
      'reset': true,
      'rows': [
        {'v': 9},
      ],
    });
    expect(m.canais.estado('linha')!.linhas.map((l) => l['v']), [9]);
  });

  test('sampled marca a entrega; mensagens: append as novas, replace só a última', () {
    final m = montar();
    final recebidas = <(String, List<Object?>)>[];
    m.canais.aoReceber((dataset, linhas) => recebidas.add((dataset, [for (final l in linhas) l['v']])));
    m.canais.sincronizar({'a': 'w1', 'b': 'w2'});
    final a = m.abertos.firstWhere((x) => x.dataset == 'a');
    final b = m.abertos.firstWhere((x) => x.dataset == 'b');
    a.dados({
      'mode': 'append',
      'window': 10,
      'sampled': true,
      'rows': [
        {'v': 1},
        {'v': 2},
      ],
    });
    b.dados({
      'mode': 'replace',
      'rows': [
        {'v': 5},
        {'v': 6},
      ],
    });
    expect(m.canais.estado('a')!.amostrado, isTrue);
    expect(m.canais.estado('b')!.amostrado, isFalse);
    expect(recebidas.map((r) => '${r.$1}: ${r.$2}'), ['a: [1, 2]', 'b: [6]']);
  });

  test('queda: mantém os dados, reconecta com Last-Event-ID e espera crescente', () async {
    final m = montar();
    m.canais.sincronizar({'linha': 'w1'});
    final a = m.abertos.single;
    a.dados({
      'rows': [
        {'v': 1},
      ],
    }, id: '41');
    a.fim.completeError(ArchBoardProblem(status: 0, code: ClientError.network));
    await esperar(1);
    final e = m.canais.estado('linha')!;
    expect(e.situacao, SituacaoDoCanal.reconectando);
    expect(e.linhas, isNotEmpty);

    await esperar(20);
    expect(m.abertos, hasLength(2));
    expect(m.abertos[1].ultimoId, '41');
    // Servidor fechou de novo: a próxima espera é maior (20 ms), e ainda não reabriu em 12 ms.
    m.abertos[1].fim.complete();
    await esperar(12);
    expect(m.abertos, hasLength(2));
    await esperar(20);
    expect(m.abertos, hasLength(3));
  });

  test('recusa do servidor: estado de erro, e nova tentativa só depois da espera de recusa', () async {
    final m = montar();
    m.canais.sincronizar({'linha': 'w1'});
    m.abertos.single.fim.completeError(ArchBoardProblem(status: 403, code: 'stream.forbidden'));
    await esperar(1);
    final e = m.canais.estado('linha')!;
    expect(e.situacao, SituacaoDoCanal.erro);
    expect((e.erro as ArchBoardProblem).code, 'stream.forbidden');
    await esperar(50);
    expect(m.abertos, hasLength(1));
    await esperar(70);
    expect(m.abertos, hasLength(2));
    m.abertos[1].dados({'rows': []});
    expect(m.canais.estado('linha')!.situacao, SituacaoDoCanal.conectado);
    expect(m.canais.estado('linha')!.erro, isNull);
  });

  test('sincronizar fecha o que saiu e não reabre o que ficou; fecharTodos cancela', () async {
    final m = montar();
    m.canais.sincronizar({'a': 'w1', 'b': 'w2'});
    m.canais.sincronizar({'b': 'w2'});
    await esperar(1);
    expect(m.abertos.firstWhere((x) => x.dataset == 'a').cancelou, isTrue);
    expect(m.abertos, hasLength(2));
    expect(m.canais.estado('a'), isNull);

    m.canais.fecharTodos();
    await esperar(30);
    expect(m.abertos.every((x) => x.cancelou), isTrue);
    expect(m.abertos, hasLength(2));
  });
}
