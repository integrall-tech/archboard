/// O contrato de widget do visualizador Flutter (RFC-003, seção 4.1; ADR-014, item 8): o mesmo `type` da web, os papéis
/// de dados e o construtor. Widgets do app entram pelo mesmo contrato.
library;

import 'dart:typed_data';

import 'package:flutter/widgets.dart';

import '../api/tipos.dart';
import '../i18n/traducao.dart';
import '../modelo/painel.g.dart';

/// Um papel de dados do widget (`value`, `category`...).
class Papel {
  const Papel(this.chave, {this.obrigatorio = false, this.multiplo = false});
  final String chave;
  final bool obrigatorio;
  final bool multiplo;
}

/// Os papéis resolvidos: campo(s) de cada papel e os obrigatórios que faltam.
class PapeisResolvidos {
  const PapeisResolvidos(this.campos, this.faltando);
  final Map<String, List<String>> campos;
  final List<String> faltando;

  /// O primeiro campo do papel, ou nulo.
  String? campo(String papel) {
    final c = campos[papel];
    return c == null || c.isEmpty ? null : c.first;
  }
}

/// Como no web: papel ligado usa o campo indicado (vários, separados por vírgula, em papel múltiplo); sem ligação, o
/// campo de mesmo nome do papel. Campo que não está nos dados é descartado.
PapeisResolvidos resolverPapeis(List<Papel> papeis, Map<String, String>? ligacao, DataResponse dados) {
  final presentes = {
    for (final f in dados.fields) f.field,
    if (dados.rows.isNotEmpty) ...dados.rows.first.keys,
  };
  final campos = <String, List<String>>{};
  final faltando = <String>[];
  for (final p in papeis) {
    final bruto = ligacao?[p.chave];
    final pedidos = bruto != null && bruto.trim().isNotEmpty
        ? bruto.split(',').map((s) => s.trim()).where((s) => s.isNotEmpty).toList()
        : [p.chave];
    final escolhidos = (p.multiplo ? pedidos : pedidos.take(1)).where(presentes.contains).toList();
    campos[p.chave] = escolhidos;
    if (p.obrigatorio && escolhidos.isEmpty) faltando.add(p.chave);
  }
  return PapeisResolvidos(campos, faltando);
}

/// O que o construtor de um widget recebe.
class ContextoDoWidget {
  const ContextoDoWidget({
    required this.widget,
    required this.dados,
    required this.papeis,
    required this.traducao,
    required this.idioma,
    this.emitir = _semEvento,
    this.extras = const {},
    this.filhos = _semFilhos,
    this.arquivo,
    this.abrirLink,
    this.recortes = const {},
  });

  final DashboardWidget widget;

  /// Os dados da chamada do widget; vazio para widget sem dados.
  final DataResponse dados;
  final PapeisResolvidos papeis;

  /// Emite um evento do widget (`select`, com o valor escolhido) para o filtro cruzado (tarefa 4.1).
  final void Function(String evento, Object? valor) emitir;
  final Traducao traducao;
  final String idioma;

  /// O que o visualizador acrescenta às `props`: num controle ligado a variável, `value`, `options` e o `label` da
  /// variável (RFC-003, seção 4.1), como no web.
  final Map<String, Object?> extras;

  /// Para widgets de estrutura (ADR-022): os filhos do widget no slot (sem slot, os filhos sem slot), numa grade interna
  /// ou em pixels relativos ao pai, no canvas; nulo sem filhos.
  final Widget? Function(String? slot) filhos;

  /// O conteúdo de um arquivo do repositório do tenant, pelo id (widget `image`); nulo fora do visualizador.
  final Future<Uint8List> Function(String id)? arquivo;

  /// Abre um link `https` do texto rico; quem abre é o app. Nulo: o link aparece, sem ação.
  final void Function(Uri link)? abrirLink;

  /// Recortes geográficos informados pelo app, por identificador (`maps.geojson`, RFC-005): `br-municipios`.
  final Map<String, Object?> recortes;

  Map<String, dynamic> get props => extras.isEmpty ? (widget.props ?? const {}) : {...?widget.props, ...extras};

  /// O texto de uma propriedade que pode ser texto ou `{pt-BR: ..., en-US: ...}` (texto por idioma).
  String? texto(String chave) => textoNoIdioma(props[chave], idioma);
}

void _semEvento(String evento, Object? valor) {}

Widget? _semFilhos(String? slot) => null;

/// Um valor que pode ser texto ou `{pt-BR: ..., en-US: ...}` (texto por idioma), no idioma do app.
String? textoNoIdioma(Object? v, String idioma) {
  if (v is String) return v;
  if (v is Map) {
    for (final l in cadeiaDeIdiomas(idioma, v.keys.map((k) => '$k').toList())) {
      final t = v[l];
      if (t is String) return t;
    }
  }
  return null;
}

/// A definição de um tipo de widget.
class DefinicaoDeWidget {
  const DefinicaoDeWidget({
    required this.tipo,
    required this.construir,
    this.versao = 1,
    this.papeis = const [],
    this.usaDados = true,
    this.aceitaTempoReal = false,
    this.categoria,
    this.semMoldura = false,
  });

  /// O mesmo `type` do painel e da web.
  final String tipo;

  /// A maior `typeVersion` que esta implementação conhece.
  final int versao;
  final List<Papel> papeis;
  final bool usaDados;

  /// Mostra dados de um dataset `stream` (RFC-003, seção 3); os demais tipos mostram aviso no lugar.
  final bool aceitaTempoReal;

  /// A categoria do catálogo (`control`, `structure`...). Num `control` ligado a variável, `change` grava a variável.
  final String? categoria;

  /// Sem fundo nem borda de cartão, salvo se o estilo do widget pedir (o `group`, ADR-022, e os de telão).
  final bool semMoldura;
  final Widget Function(BuildContext context, ContextoDoWidget ctx) construir;
}

/// O registro de widgets por `type`, aberto a widgets do app (tarefa 2.4).
class RegistroDeWidgets {
  RegistroDeWidgets([Iterable<DefinicaoDeWidget> definicoes = const []]) {
    definicoes.forEach(registrar);
  }

  final _porTipo = <String, DefinicaoDeWidget>{};

  /// Registra (ou substitui) a implementação de um tipo.
  void registrar(DefinicaoDeWidget d) => _porTipo[d.tipo] = d;

  DefinicaoDeWidget? de(String tipo) => _porTipo[tipo];

  Iterable<String> get tipos => _porTipo.keys;

  /// Um registro com estas definições e mais as de [outros], que vencem.
  RegistroDeWidgets com(Iterable<DefinicaoDeWidget> outros) => RegistroDeWidgets([..._porTipo.values, ...outros]);
}
