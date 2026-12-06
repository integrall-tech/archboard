/// `ArchBoardViewer` (tarefas 2.1, 2.2, 2.5 e 2.6): exibe uma publicação pelo identificador ou pelo slot, sem estado
/// global. Cliente, variáveis, dados e atualização são desta instância.
library;

import 'dart:async';

import 'package:flutter/material.dart';

import '../api/cliente.dart';
import '../api/problema.dart';
import '../api/tipos.dart';
import '../i18n/traducao.dart';
import '../modelo/painel.g.dart';
import '../widgets/contrato.dart';
import '../widgets/graficos.dart';
import '../widgets/indicadores.dart';
import '../widgets/tabelas.dart';
import 'agendador.dart';
import 'filtros.dart';
import 'guarda.dart';
import 'grade.dart';
import 'periodo.dart';
import 'tema.dart';
import 'variaveis.dart';

/// Maior `schemaVersion` que este visualizador conhece (ADR-012).
const versaoDeEsquemaSuportada = 1;

/// Os widgets com versão nativa nesta versão do pacote.
final widgetsNativos = RegistroDeWidgets([cartaoDeKpi, contador, medidor, anelDeProgresso, ...graficos, ranking, tabelaDeDados]);

/// O que fazer com widget sem versão nativa (RFC-005, `mobile.unsupported-widget`).
enum SemVersaoNativa {
  aviso,
  ocultar;

  /// `notice` e `webview` mostram o aviso (o `webview` fica para a Fase B); `hide` oculta.
  static SemVersaoNativa doParametro(Object? valor) => valor == 'hide' ? ocultar : aviso;
}

class ArchBoardViewer extends StatefulWidget {
  const ArchBoardViewer({
    super.key,
    required this.api,
    this.releaseId,
    this.slot,
    this.variables = const {},
    this.idioma = idiomaPadrao,
    this.mensagens = const {},
    this.widgets = const [],
    this.temaClaro,
    this.temaEscuro,
    this.guarda,
    this.intervaloDeReconexao = const Duration(seconds: 30),
  }) : assert(releaseId != null || slot != null, 'releaseId ou slot');

  final ArchBoardApi api;

  /// Publicação a exibir.
  final String? releaseId;

  /// Ou o slot do app; o servidor escolhe a publicação para o usuário (RFC-004, seção 3).
  final String? slot;

  /// Valores de variáveis vindos do app, sobre os padrões do painel.
  final Map<String, Object?> variables;
  final String idioma;

  /// Mensagens do app por idioma, sobre as do pacote.
  final Map<String, Map<String, String>> mensagens;

  /// Widgets do app; substituem os nativos de mesmo `type`.
  final List<DefinicaoDeWidget> widgets;

  /// Temas do app para quando o painel pede o esquema oposto ao atual.
  final ThemeData? temaClaro, temaEscuro;

  /// Onde guardar a última publicação e os últimos dados para abrir sem conexão (tarefa 5.3), com
  /// `mobile.offline-cache` ligado. **Uma por usuário:** o app a cria numa pasta só daquele usuário e tenant. Sem
  /// guarda, nada é gravado.
  final GuardaLocal? guarda;

  /// Com algo guardado na tela, de quanto em quanto tempo tentar a conexão de novo.
  final Duration intervaloDeReconexao;

  @override
  State<ArchBoardViewer> createState() => _ArchBoardViewerState();
}

class _ArchBoardViewerState extends State<ArchBoardViewer> with WidgetsBindingObserver {
  Release? _publicacao;
  Object? _erro;
  Map<String, Object?> _parametros = const {};
  Map<String, Object?> _escolhas = {};
  late AgendadorDeDados _agendador;
  Timer? _relogio;
  Timer? _reconexao;

  /// A publicação na tela veio da guarda, e não do servidor.
  var _publicacaoGuardada = false;
  String _hoje = dataIso(DateTime.now());
  var _emPrimeiroPlano = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _agendador = AgendadorDeDados(_buscar)..addListener(_mudou);
    _carregar();
  }

  @override
  void didUpdateWidget(ArchBoardViewer old) {
    super.didUpdateWidget(old);
    if (old.releaseId != widget.releaseId || old.slot != widget.slot || old.api != widget.api) {
      _agendador
        ..removeListener(_mudou)
        ..dispose();
      _agendador = AgendadorDeDados(_buscar)..addListener(_mudou);
      _publicacao = null;
      _erro = null;
      _escolhas = {};
      _carregar();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _relogio?.cancel();
    _reconexao?.cancel();
    _agendador
      ..removeListener(_mudou)
      ..dispose();
    super.dispose();
  }

  /// Atualização automática pausada em segundo plano; ao voltar, busca de novo.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final ativo = state == AppLifecycleState.resumed;
    if (ativo == _emPrimeiroPlano) return;
    _emPrimeiroPlano = ativo;
    if (ativo && _publicacao != null) _atualizar();
  }

  void _mudou() {
    if (!mounted) return;
    setState(() {});
    _vigiarConexao();
  }

  CacheDoPainel? get _cache => widget.guarda == null ? null : CacheDoPainel(widget.guarda!, widget.api.baseUrl);

  /// `mobile.offline-cache` (RFC-005), ligado por padrão.
  bool get _guardar => _cache != null && _parametros['mobile.offline-cache'] != false;

  /// Com publicação ou dados guardados na tela, tenta a conexão de tempos em tempos; quando volta, recarrega, e a
  /// indicação de dados antigos some.
  void _vigiarConexao() {
    final precisa = _publicacaoGuardada || _agendador.temAntigo;
    if (!precisa) {
      _reconexao?.cancel();
      _reconexao = null;
    } else {
      _reconexao ??= Timer.periodic(widget.intervaloDeReconexao, (_) {
        if (_emPrimeiroPlano) _reconectar();
      });
    }
  }

  void _reconectar() {
    if (_publicacaoGuardada) {
      _carregar();
    } else {
      _agendador.atualizar();
    }
  }

  Future<void> _carregar() async {
    final pedido = widget.releaseId;
    try {
      final configuracao = widget.api.viewerSettings().catchError((Object _) => <String, dynamic>{});
      final r = pedido != null ? await widget.api.release(pedido) : await widget.api.releaseForSlot(widget.slot!);
      final p = await configuracao;
      if (!mounted || pedido != widget.releaseId) return;
      final voltou = _publicacaoGuardada;
      setState(() {
        _publicacao = r;
        _parametros = p;
        _publicacaoGuardada = false;
      });
      _iniciarRelogio();
      if (voltou) _agendador.atualizar();
      _vigiarConexao();
      if (_guardar) unawaited(_cache!.gravarPublicacao(pedido, widget.slot, r, p));
    } catch (e) {
      if (!mounted) return;
      // Sem conexão: a última publicação guardada, se houver. Recusa do servidor é erro, e não abre a guarda.
      final guardada = _semConexao(e) && _publicacao == null && _cache != null
          ? await _cache!.lerPublicacao(pedido, widget.slot)
          : null;
      if (!mounted || pedido != widget.releaseId) return;
      if (guardada != null && guardada.configuracao['mobile.offline-cache'] != false) {
        setState(() {
          _publicacao = guardada.publicacao;
          _parametros = guardada.configuracao;
          _publicacaoGuardada = true;
        });
        _vigiarConexao();
      } else if (_publicacao == null) {
        setState(() => _erro = e);
      }
    }
  }

  static bool _semConexao(Object e) => e is ArchBoardProblem && e.status == 0;

  Future<DataResponse> _buscar(ChamadaDeDados c) async {
    final releaseId = _publicacao!.id;
    try {
      final r = await widget.api.queryData(
          DataRequest(releaseId: releaseId, widgetId: c.widgetIds.first, dataset: c.dataset, params: c.params));
      if (_guardar) unawaited(_cache!.gravarDados(releaseId, c.chave, r, DateTime.now()));
      return r;
    } catch (e) {
      // Sem conexão: depois que o agendador registrar a falha, os últimos dados guardados entram como antigos.
      if (_semConexao(e) && _cache != null && _parametros['mobile.offline-cache'] != false) {
        unawaited(_cache!.lerDados(releaseId, c.chave).then((g) {
          if (g != null && mounted) _agendador.usarGuardado(c.chave, g.resposta, g.atualizadoEm);
        }));
      }
      rethrow;
    }
  }

  void _iniciarRelogio() {
    _relogio?.cancel();
    final r = _publicacao!.document['refresh'];
    final s = r is Map && r['intervalSeconds'] is num ? (r['intervalSeconds'] as num).toInt() : 0;
    if (s <= 0) return;
    _relogio = Timer.periodic(Duration(seconds: s), (_) {
      if (_emPrimeiroPlano) _atualizar();
    });
  }

  void _atualizar() {
    // Dia novo: os períodos mudam, as chaves das chamadas também, e o próximo build sincroniza.
    final agora = dataIso(DateTime.now());
    if (agora != _hoje) {
      setState(() => _hoje = agora);
    } else {
      _agendador.atualizar();
    }
  }

  /// Filtro cruzado sem blueprint: o evento grava o `value` na variável ligada; o mesmo valor de novo limpa.
  void _evento(DashboardWidget w, String evento, Object? valor) {
    final ligacoes = (w.interactions ?? const <Interaction>[]).where((i) => i.event == evento);
    if (ligacoes.isEmpty || valor == null) return;
    setState(() {
      for (final l in ligacoes) {
        if (_escolhas.containsKey(l.variable) && '${_escolhas[l.variable]}' == '$valor') {
          _escolhas.remove(l.variable);
        } else {
          _escolhas[l.variable] = valor;
        }
      }
    });
  }

  /// Muda o valor escolhido de uma variável (controles e filtros do painel).
  void definirVariavel(String chave, Object? valor) => setState(() {
        if (valor == null) {
          _escolhas.remove(chave);
        } else {
          _escolhas[chave] = valor;
        }
      });

  @override
  Widget build(BuildContext context) {
    final traducao = Traducao(widget.idioma, doApp: widget.mensagens);
    final publicacao = _publicacao;
    if (_erro != null) {
      return _Aviso(traducao('visualizador.erro-ao-carregar'), icone: Icons.error_outline, chave: 'viewer-error');
    }
    if (publicacao == null) {
      return Center(
          child: Semantics(label: traducao('visualizador.carregando'), child: const CircularProgressIndicator()));
    }
    final versao = publicacao.document['schemaVersion'];
    if (versao is! num || versao > versaoDeEsquemaSuportada) {
      return _Aviso(
          traducao('visualizador.versao-esquema', {'version': '$versao', 'known': '$versaoDeEsquemaSuportada'}),
          icone: Icons.system_update,
          chave: 'viewer-schema');
    }
    final painel = publicacao.dashboard;
    if (painel.layout.mode != 'grid') {
      // Canvas fica para a Fase B (tarefa 2.3).
      return _Aviso(traducao('visualizador.modo-desconhecido', {'mode': painel.layout.mode}),
          icone: Icons.info_outline, chave: 'viewer-mode');
    }

    final valores = resolverValores(painel.variables, controle: _escolhas, doApp: widget.variables);
    final registro = widgetsNativos.com(widget.widgets);
    final semVersao = SemVersaoNativa.doParametro(_parametros['mobile.unsupported-widget']);
    final visiveis = widgetsDaGrade(painel.widgets)
        .where((w) => registro.de(w.type) != null || semVersao == SemVersaoNativa.aviso)
        .toList();

    final ligacoes = [
      for (final w in visiveis)
        if (w.data != null && registro.de(w.type)?.usaDados != false)
          (widgetId: w.id, dataset: w.data!.dataset, params: resolverParametros(w.data!.params, valores)),
    ];
    final chamadas = planejarChamadas(ligacoes);
    final chavePorWidget = {for (final c in chamadas) for (final id in c.widgetIds) id: c.chave};
    // Sincroniza depois do quadro: o agendador avisa, e avisar durante o build não pode.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _agendador.sincronizar(chamadas);
    });

    final tema = TemaDoPainel.resolver(painel.theme, Theme.of(context),
        claroDoApp: widget.temaClaro, escuroDoApp: widget.temaEscuro);
    final grade = montarGrade(painel.layout, visiveis);
    final antigos = [
      for (final c in chamadas)
        if (_agendador.estado(c.chave) case Carregado(antigo: true, :final atualizadoEm)) atualizadoEm,
    ];

    return TemaDoPainelEscopo(
      tema: tema,
      child: Theme(
        data: tema.material,
        child: ColoredBox(
          color: tema.fundo,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (antigos.isNotEmpty) _Offline(traducao, antigos.reduce((a, b) => a.isBefore(b) ? a : b), widget.idioma),
              BarraDeFiltros(
                painel: painel,
                valores: valores,
                brutos: {
                  for (final v in painel.variables ?? const <Variable>[])
                    v.key: _escolhas[v.key] ?? widget.variables[v.key] ?? v.defaultValue,
                },
                definir: definirVariavel,
                hoje: DateTime.now(),
                traducao: traducao,
                idioma: widget.idioma,
              ),
              Expanded(
                child: LayoutBuilder(builder: (context, limites) {
                  final bp = grade.breakpointPara(limites.maxWidth);
                  return _Grade(
                    grade: grade,
                    breakpoint: bp,
                    largura: limites.maxWidth,
                    celula: (id) {
                      final w = visiveis.firstWhere((w) => w.id == id);
                      final chave = chavePorWidget[id];
                      return _Celula(
                        widget: w,
                        definicao: registro.de(w.type),
                        estado: chave == null ? null : _agendador.estado(chave),
                        tentarDeNovo: chave == null ? null : () => _agendador.tentarDeNovo(chave),
                        traducao: traducao,
                        idioma: widget.idioma,
                        tema: tema,
                        aoEvento: (evento, valor) => _evento(w, evento, valor),
                      );
                    },
                  );
                }),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// A grade no breakpoint ativo: colunas de largura igual, linhas de altura fixa, rolagem vertical.
class _Grade extends StatelessWidget {
  const _Grade({required this.grade, required this.breakpoint, required this.largura, required this.celula});
  final Grade grade;
  final String breakpoint;
  final double largura;
  final Widget Function(String id) celula;

  @override
  Widget build(BuildContext context) {
    final colunas = grade.colunasDe(breakpoint);
    final espaco = grade.espaco.toDouble();
    final linha = grade.alturaDaLinha.toDouble();
    final largDaColuna = (largura - espaco * (colunas + 1)) / colunas;
    final itens = grade.itens[breakpoint]!;
    var altura = 0.0;
    final posicionados = <Widget>[];
    for (final it in itens) {
      final top = espaco + it.y * (linha + espaco);
      final alto = it.h * linha + (it.h - 1) * espaco;
      if (top + alto > altura) altura = top + alto;
      posicionados.add(Positioned(
        key: ValueKey(it.id),
        left: espaco + it.x * (largDaColuna + espaco),
        top: top,
        width: it.w * largDaColuna + (it.w - 1) * espaco,
        height: alto,
        child: celula(it.id),
      ));
    }
    return SingleChildScrollView(
      key: const ValueKey('archboard-grid'),
      child: SizedBox(height: altura + espaco, child: Stack(children: posicionados)),
    );
  }
}

/// Um widget com moldura e os estados de carregamento, vazio e erro (tarefa 2.5).
class _Celula extends StatelessWidget {
  const _Celula({
    required this.widget,
    required this.definicao,
    required this.estado,
    required this.tentarDeNovo,
    required this.traducao,
    required this.idioma,
    required this.tema,
    required this.aoEvento,
  });

  final DashboardWidget widget;
  final DefinicaoDeWidget? definicao;
  final EstadoDaChamada? estado;
  final VoidCallback? tentarDeNovo;
  final Traducao traducao;
  final String idioma;
  final TemaDoPainel tema;
  final void Function(String evento, Object? valor) aoEvento;

  @override
  Widget build(BuildContext context) {
    final estilo = widget.style;
    return Semantics(
      container: true,
      identifier: 'cell-${widget.id}',
      child: Container(
        key: ValueKey('cell-${widget.id}'),
        clipBehavior: Clip.antiAlias,
        decoration: BoxDecoration(
          color: corDeHex(estilo?.background) ?? tema.superficie,
          border: Border.all(color: corDeHex(estilo?.borderColor) ?? tema.borda, width: (estilo?.borderWidth ?? 1).toDouble()),
          borderRadius: BorderRadius.circular((estilo?.radius ?? 8).toDouble()),
        ),
        child: _conteudo(context),
      ),
    );
  }

  Widget _conteudo(BuildContext context) {
    final d = definicao;
    if (d == null) {
      // Sem versão nativa (tarefa 3.7): aviso no lugar do widget; os demais continuam.
      final nome = traducao('widget.tipo.${widget.type}');
      return _Mensagem(
          traducao('widget.sem-versao-nativa', {'type': nome == 'widget.tipo.${widget.type}' ? widget.type : nome}),
          tema: tema,
          icone: Icons.web_asset_off);
    }
    if (widget.typeVersion > d.versao) return _Mensagem(traducao('widget.erro.exibir'), tema: tema, icone: Icons.error_outline);
    var dados = const DataResponse(fields: [], rows: []);
    if (d.usaDados && widget.data != null) {
      switch (estado) {
        case null || Carregando():
          return const Center(child: SizedBox.square(dimension: 24, child: CircularProgressIndicator(strokeWidth: 2)));
        case ComErro():
          return _Mensagem(traducao('widget.erro.titulo'),
              tema: tema, icone: Icons.cloud_off, acao: tentarDeNovo, rotuloDaAcao: traducao('widget.tentar-de-novo'));
        case Carregado(:final resposta):
          dados = resposta;
      }
    }
    final papeis = resolverPapeis(d.papeis, widget.data?.mapping, dados);
    if (d.usaDados && widget.data != null && (dados.rows.isEmpty || papeis.faltando.isNotEmpty)) {
      return _Mensagem(traducao('widget.vazio'), tema: tema);
    }
    return Builder(
      builder: (context) {
        try {
          return d.construir(
              context, ContextoDoWidget(
                  widget: widget, dados: dados, papeis: papeis, traducao: traducao, idioma: idioma, emitir: aoEvento));
        } catch (_) {
          return _Mensagem(traducao('widget.erro.exibir'), tema: tema, icone: Icons.error_outline);
        }
      },
    );
  }
}

class _Mensagem extends StatelessWidget {
  const _Mensagem(this.texto, {required this.tema, this.icone, this.acao, this.rotuloDaAcao});
  final String texto;
  final TemaDoPainel tema;
  final IconData? icone;
  final VoidCallback? acao;
  final String? rotuloDaAcao;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(8),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            if (icone != null) Icon(icone, color: tema.secundario, size: 20),
            Text(texto, textAlign: TextAlign.center, style: TextStyle(color: tema.secundario, fontSize: 13)),
            if (acao != null) TextButton(onPressed: acao, child: Text(rotuloDaAcao!)),
          ]),
        ),
      );
}

class _Aviso extends StatelessWidget {
  const _Aviso(this.texto, {required this.icone, required this.chave});
  final String texto;
  final IconData icone;
  final String chave;

  @override
  Widget build(BuildContext context) => Center(
        key: ValueKey(chave),
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            Icon(icone, size: 32),
            const SizedBox(height: 8),
            Text(texto, textAlign: TextAlign.center),
          ]),
        ),
      );
}

/// Faixa de dados antigos, com a hora da atualização mais antiga em uso (tarefa 5.3).
class _Offline extends StatelessWidget {
  const _Offline(this.traducao, this.hora, this.idioma);
  final Traducao traducao;
  final DateTime hora;
  final String idioma;

  @override
  Widget build(BuildContext context) {
    final local = hora.toLocal();
    final texto = '${local.hour.toString().padLeft(2, '0')}:${local.minute.toString().padLeft(2, '0')}';
    return Material(
      key: const ValueKey('viewer-offline'),
      color: Theme.of(context).colorScheme.secondaryContainer,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        child: Text(traducao('visualizador.offline', {'hora': texto}),
            style: TextStyle(color: Theme.of(context).colorScheme.onSecondaryContainer)),
      ),
    );
  }
}
