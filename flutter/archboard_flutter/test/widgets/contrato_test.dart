import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:archboard_flutter/src/visualizador/tema.dart';
import 'package:archboard_flutter/src/widgets/contrato.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Contrato de widget, formato de números e tema (tarefas 2.4, 2.7 e 3.1), com as regras do web.
void main() {
  group('papéis', () {
    const dados = DataResponse(fields: [DataField(field: 'total')], rows: [
      {'total': 1, 'qtd': 2, 'regiao': 'Sul'},
    ]);

    test('ligação, campo de mesmo nome, vários num papel múltiplo e obrigatório que falta', () {
      final r = resolverPapeis(
        const [Papel('value', obrigatorio: true), Papel('series', multiplo: true), Papel('category'), Papel('x', obrigatorio: true)],
        {'series': 'total, qtd, inexistente', 'category': 'regiao,qtd'},
        dados,
      );
      expect(r.campo('value'), isNull);
      expect(r.campos['series'], ['total', 'qtd']);
      expect(r.campos['category'], ['regiao']);
      expect(r.faltando, ['value', 'x']);
    });

    test('registro aberto: widget do app substitui o nativo de mesmo type', () {
      Widget nada(BuildContext c, ContextoDoWidget x) => const SizedBox();
      final doApp = DefinicaoDeWidget(tipo: 'kpi-card', construir: nada, versao: 3);
      final r = widgetsNativos.com([doApp, DefinicaoDeWidget(tipo: 'meu-widget', construir: nada)]);
      expect(r.de('kpi-card')!.versao, 3);
      expect(r.de('meu-widget'), isNotNull);
      expect(widgetsNativos.de('kpi-card')!.versao, 1);
    });
  });

  group('formato', () {
    test('formatos no idioma do app', () {
      expect(formatarNumero(1234.5, formato: 'currency', unidade: 'BRL', idioma: 'pt-BR'), 'R\$ 1.234,50');
      expect(formatarNumero(1234.5, formato: 'integer', idioma: 'en-US'), '1,235');
      expect(formatarNumero(71, formato: 'percent', idioma: 'pt-BR'), '71%');
      expect(formatarNumero(86.83, formato: 'percent', idioma: 'pt-BR'), '86,8%');
      expect(formatarNumero(0, formato: 'compact', unidade: 'BRL', idioma: 'pt-BR'), 'R\$\u00a00');
      expect(formatarNumero(184320, formato: 'compact', idioma: 'pt-BR'), '184,3\u00a0mil');
      expect(formatarNumero(1.5, idioma: 'es'), '1,5');
      expect(formatarNumero('x', idioma: 'pt-BR'), '—');
    });

    test('agregação: soma, primeira linha e coluna sem número', () {
      final linhas = [
        {'v': 2},
        {'v': '3'},
        {'v': null},
      ];
      expect(agregar(linhas, 'v'), 5);
      expect(agregar(linhas, 'v', 'first'), 2);
      expect(agregar(linhas, 'outro'), isNull);
    });
  });

  group('tema', () {
    final claro = ThemeData(brightness: Brightness.light);

    test('esquema do painel vence o do app; sem ele, herda', () {
      expect(TemaDoPainel.resolver(null, claro).esquema, Brightness.light);
      final escuro = TemaDoPainel.resolver(const DashboardTheme(scheme: 'dark'), claro);
      expect(escuro.esquema, Brightness.dark);
      expect(escuro.material.brightness, Brightness.dark);
    });

    test('paleta pelo identificador, desconhecida cai na default, e fundo do painel', () {
      final t = TemaDoPainel.resolver(const DashboardTheme(palette: 'warm', background: '#102030'), claro);
      expect(t.serie(0), const Color(0xFFC2410C));
      expect(t.fundo, const Color(0xFF102030));
      expect(resolverPaleta('nao-existe', Brightness.dark).first, const Color(0xFF5AA9EC));
      expect(t.serie(8), t.serie(0));
    });
  });
}
