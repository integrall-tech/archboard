import 'dart:async';

import 'package:archboard_flutter/src/api/problema.dart';
import 'package:archboard_flutter/src/api/tipos.dart';
import 'package:archboard_flutter/src/modelo/painel.g.dart';
import 'package:archboard_flutter/src/visualizador/agendador.dart';
import 'package:archboard_flutter/src/visualizador/grade.dart';
import 'package:archboard_flutter/src/visualizador/periodo.dart';
import 'package:archboard_flutter/src/visualizador/variaveis.dart';
import 'package:flutter_test/flutter_test.dart';

/// O núcleo do visualizador (tarefas 2.2, 2.6 e 4.1): as mesmas regras do visualizador web.
void main() {
  final agora = DateTime(2026, 12, 5, 10);

  group('período', () {
    test('presets e mês', () {
      expect(paraPeriodo('thisMonth', agora), {'inicio': '2026-12-01', 'fim': '2026-12-31'});
      expect(paraPeriodo('lastMonth', DateTime(2026, 1, 10)), {'inicio': '2025-12-01', 'fim': '2025-12-31'});
      expect(paraPeriodo('last7Days', agora), {'inicio': '2026-11-29', 'fim': '2026-12-05'});
      expect(paraPeriodo('2026-02', agora), {'inicio': '2026-02-01', 'fim': '2026-02-28'});
    });

    test('objeto válido passa; data inválida ou invertida não', () {
      expect(paraPeriodo({'inicio': '2026-11-01', 'fim': '2026-11-30'}, agora), {'inicio': '2026-11-01', 'fim': '2026-11-30'});
      expect(paraPeriodo({'inicio': '2026-02-30', 'fim': '2026-03-01'}, agora), isNull);
      expect(paraPeriodo({'inicio': '2026-12-01', 'fim': '2026-11-01'}, agora), isNull);
      expect(paraData('yesterday', agora), '2026-12-04');
    });
  });

  group('variáveis', () {
    const periodo = Variable(key: 'periodo', type: 'dateRange', defaultValue: 'thisMonth');
    test('controle, app e padrão, nessa ordem; valor que não se encaixa cai para o próximo', () {
      expect(resolverValores([periodo], agora: agora)['periodo'], {'inicio': '2026-12-01', 'fim': '2026-12-31'});
      expect(resolverValores([periodo], doApp: {'periodo': '2026-11'}, agora: agora)['periodo'],
          {'inicio': '2026-11-01', 'fim': '2026-11-30'});
      expect(resolverValores([periodo], controle: {'periodo': 'nada'}, doApp: {'periodo': '2026-10'}, agora: agora)['periodo'],
          {'inicio': '2026-10-01', 'fim': '2026-10-31'});
    });

    test('parâmetros: valor inteiro com o tipo, caminho, texto embutido e omissão', () {
      final valores = {
        'periodo': {'inicio': '2026-12-01', 'fim': '2026-12-31'},
        'filial': 'mga',
      };
      final p = resolverParametros({
        'dataDe': '{{periodo.inicio}}',
        'periodo': '{{periodo}}',
        'rotulo': 'Filial {{filial}}',
        'ausente': '{{naoExiste}}',
      }, valores);
      expect(p, {
        'dataDe': '2026-12-01',
        'periodo': {'inicio': '2026-12-01', 'fim': '2026-12-31'},
        'rotulo': 'Filial mga',
      });
    });
  });

  group('grade', () {
    DashboardWidget w(String id, Placement p, {bool hidden = false}) =>
        DashboardWidget(id: id, type: 'kpi-card', typeVersion: 1, placement: p, hidden: hidden);
    const layout = Layout(mode: 'grid', columns: 24, rowHeight: 16, gap: 8);

    test('breakpoint pela largura; o que falta usa o maior mais próximo', () {
      final g = montarGrade(layout, [
        w('a', const Placement(lg: GridCell(x: 0, y: 0, w: 12, h: 3), xs: GridCell(x: 0, y: 3, w: 24, h: 4))),
        w('b', const Placement(lg: GridCell(x: 12, y: 0, w: 12, h: 3))),
        w('oculto', const Placement(lg: GridCell(x: 0, y: 9, w: 6, h: 2)), hidden: true),
      ]);
      expect(g.breakpointPara(1300), 'lg');
      expect(g.breakpointPara(800), 'sm');
      expect(g.breakpointPara(500), 'xs');
      expect(g.breakpointPara(320), empilhado);
      expect(g.itens['md'], [const ItemDaGrade('a', 0, 0, 12, 3), const ItemDaGrade('b', 12, 0, 12, 3)]);
      expect(g.itens['xs']!.first, const ItemDaGrade('a', 0, 3, 24, 4));
      expect(g.itens['lg']!.map((i) => i.id), isNot(contains('oculto')));
    });

    test('empilhado: uma coluna, na ordem de leitura do maior layout', () {
      final g = montarGrade(layout, [
        w('direita', const Placement(lg: GridCell(x: 12, y: 0, w: 12, h: 3))),
        w('baixo', const Placement(lg: GridCell(x: 0, y: 3, w: 24, h: 5))),
        w('esquerda', const Placement(lg: GridCell(x: 0, y: 0, w: 12, h: 2))),
      ]);
      expect(g.itens[empilhado], [
        const ItemDaGrade('esquerda', 0, 0, 1, 2),
        const ItemDaGrade('direita', 0, 2, 1, 3),
        const ItemDaGrade('baixo', 0, 5, 1, 5),
      ]);
      expect(g.colunasDe(empilhado), 1);
    });

    test('posição fora da grade é limitada', () {
      final g = montarGrade(layout, [w('a', const Placement(lg: GridCell(x: 30, y: -2, w: 40, h: 0)))]);
      expect(g.itens['lg']!.single, const ItemDaGrade('a', 0, 0, 24, 1));
    });
  });

  group('agendador', () {
    DataResponse resposta(int v) => DataResponse(fields: const [], rows: [{'v': v}]);

    test('uma chamada por dataset e parâmetros, em qualquer ordem das chaves', () {
      final chamadas = planejarChamadas([
        (widgetId: 'w1', dataset: 'd', params: {'a': 1, 'b': 2}),
        (widgetId: 'w2', dataset: 'd', params: {'b': 2, 'a': 1}),
        (widgetId: 'w3', dataset: 'd', params: {'a': 9}),
      ]);
      expect(chamadas, hasLength(2));
      expect(chamadas.first.widgetIds, ['w1', 'w2']);
    });

    test('atualizar mantém os dados na tela até chegar a resposta nova', () async {
      var n = 0;
      final pendente = Completer<DataResponse>();
      final ag = AgendadorDeDados((c) => ++n == 1 ? Future.value(resposta(1)) : pendente.future, agora: () => agora);
      final c = planejarChamadas([(widgetId: 'w', dataset: 'd', params: const {})]);
      ag.sincronizar(c);
      await Future<void>.delayed(Duration.zero);
      expect((ag.estado(c.first.chave) as Carregado).resposta.rows.single['v'], 1);
      ag.atualizar();
      final durante = ag.estado(c.first.chave) as Carregado;
      expect(durante.atualizando, isTrue);
      expect(durante.resposta.rows.single['v'], 1);
      pendente.complete(resposta(2));
      await Future<void>.delayed(Duration.zero);
      expect((ag.estado(c.first.chave) as Carregado).resposta.rows.single['v'], 2);
    });

    test('sem conexão, fica o último resultado marcado como antigo; recusa do servidor é erro', () async {
      var n = 0;
      final ag = AgendadorDeDados((c) {
        n++;
        if (n == 1) return Future.value(resposta(1));
        if (n == 2) return Future.error(ArchBoardProblem(status: 0, code: ClientError.network));
        return Future.error(ArchBoardProblem(status: 403, code: 'permission.denied'));
      });
      final c = planejarChamadas([(widgetId: 'w', dataset: 'd', params: const {})]);
      ag.sincronizar(c);
      await Future<void>.delayed(Duration.zero);
      ag.atualizar();
      await Future<void>.delayed(Duration.zero);
      final semRede = ag.estado(c.first.chave) as Carregado;
      expect(semRede.antigo, isTrue);
      expect(semRede.resposta.rows.single['v'], 1);
      ag.atualizar();
      await Future<void>.delayed(Duration.zero);
      expect(ag.estado(c.first.chave), isA<ComErro>());
    });

    test('resposta de chamada que saiu não vale mais', () async {
      final pendente = Completer<DataResponse>();
      final ag = AgendadorDeDados((c) => pendente.future);
      final c = planejarChamadas([(widgetId: 'w', dataset: 'd', params: const {})]);
      ag.sincronizar(c);
      ag.sincronizar(const []);
      pendente.complete(resposta(1));
      await Future<void>.delayed(Duration.zero);
      expect(ag.estado(c.first.chave), isNull);
    });
  });
}
