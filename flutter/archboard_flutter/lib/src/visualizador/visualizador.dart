/// `ArchBoardViewer` (tarefas 2.1, 2.2, 2.5 e 2.6): exibe uma publicação pelo identificador ou pelo slot, sem estado
/// global. Cliente, variáveis, dados e atualização são desta instância.
library;

import 'dart:async';

import 'package:clock/clock.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../api/cliente.dart';
import '../api/problema.dart';
import '../api/sse.dart';
import '../blueprint/expressoes.dart' show Limites, limitesPadrao;
import '../blueprint/motor.dart';
import '../api/tipos.dart';
import '../i18n/traducao.dart';
import '../modelo/painel.g.dart';
import '../widgets/conteudo.dart';
import '../widgets/contrato.dart';
import '../widgets/controles.dart';
import '../widgets/estrutura.dart';
import '../widgets/mapa.dart';
import '../widgets/telao.dart';
import '../widgets/graficos.dart';
import '../widgets/indicadores.dart';
import '../widgets/tabelas.dart';
import 'agendador.dart';
import 'canvas.dart';
import 'filtros.dart';
import 'guarda.dart';
import 'grade.dart';
import 'periodo.dart';
import 'tema.dart';
import 'tempo_real.dart';
import 'variaveis.dart';

/// Código da recusa de `/data` para um dataset `stream` (RFC-002, seção 8).
const streamWrongType = 'dataset.stream.wrong-type';

/// Maior `schemaVersion` que este visualizador conhece (ADR-012).
const versaoDeEsquemaSuportada = 1;

/// Os widgets com versão nativa nesta versão do pacote.
final widgetsNativos = RegistroDeWidgets([
  cartaoDeKpi,
  contador,
  medidor,
  anelDeProgresso,
  barraDeMeta,
  ...graficos,
  ranking,
  tabelaDeDados,
  ...conteudo,
  ...controles,
  ...estrutura,
  ...telao,
  mapa,
]);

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
    this.aoNavegar,
    this.aoAbrirLink,
    this.geojson = const {},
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

  /// Navegação pedida por um nó `navigate` do blueprint (tarefa 4.5; RFC-004, seção 1.3): rota do app, declarada no
  /// tenant em `blueprint.navigate-routes`, com os parâmetros calculados, ou outro painel por slot. Quem navega é o
  /// app (por exemplo, `Navigator.pushNamed(context, r.rota, arguments: r.parametros)`); sem `aoNavegar`, nada acontece.
  final void Function(PedidoDeNavegacao pedido)? aoNavegar;

  /// Link `https` tocado num texto rico (tarefa 3.4): quem abre é o app (por exemplo, com o `url_launcher`). Sem
  /// `aoAbrirLink`, o link aparece, sem ação. Outro esquema nunca vira link.
  final void Function(Uri link)? aoAbrirLink;

  /// Recortes geográficos informados pelo app, por identificador (`maps.geojson`, RFC-005; ADR-021, adendo de
  /// 08/12/2026), com o GeoJSON já decodificado: `br-municipios` para o mapa por município. O de UF vem no pacote.
  final Map<String, Object?> geojson;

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
  String _hoje = dataIso(clock.now());
  var _emPrimeiroPlano = true;

  /// Blueprint (tarefa 4.4): um motor por publicação, com os parâmetros do tenant.
  MotorDoBlueprint? _motor;

  /// Widgets ocultos por nó `visibility`: o espaço fica na grade.
  Set<String> _ocultos = {};

  /// Popups abertos, um por nó `popup`, na ordem de abertura.
  List<PedidoDePopup> _popups = [];

  /// Do último build: as variáveis resolvidas e a chamada de cada widget, para os efeitos do motor.
  Map<String, Object?> _valoresAtuais = const {};
  Map<String, String> _chavePorWidget = const {};
  List<DashboardWidget> _widgetsAtuais = const [];

  /// Datasets de tempo real (ADR-011): descobertos pela recusa de `/data` com `dataset.stream.wrong-type` (RFC-002,
  /// seção 8); a partir daí, os dados vêm do canal, e não de `/data`.
  Set<String> _streams = {};
  late final CanaisDeTempoReal _canais;
  late final VoidCallback _pararMensagens;

  /// Tela cheia do canvas (tarefa 2.3): uma rota por cima do app, que redesenha a cada build deste estado.
  Route<void>? _rotaDaTelaCheia;
  final _versaoDaTelaCheia = ValueNotifier<int>(0);
  Widget Function(BuildContext context)? _construirTelaCheia;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _agendador = AgendadorDeDados(_buscar)..addListener(_mudou);
    _canais = CanaisDeTempoReal(_abrirCanal)..addListener(_mudouCanal);
    // Nó `stream` do blueprint: as mensagens do mesmo canal dos widgets, sem abrir outro.
    _pararMensagens = _canais.aoReceber((dataset, linhas) {
      for (final w in _widgetsAtuais) {
        if (w.data?.dataset != dataset) continue;
        for (final l in linhas) {
          _motor?.mensagemDeTempoReal(w.id, l);
        }
      }
    });
    _carregar();
  }

  Future<void> _abrirCanal(String dataset, String widgetId, void Function(EventoDoCanal) aoEvento,
      {String? ultimoId, required Future<void> cancelado}) {
    final publicacao = _publicacao;
    if (publicacao == null) return Future.value();
    return widget.api.abrirCanal(CanalDeTempoReal(releaseId: publicacao.id, widgetId: widgetId, dataset: dataset), aoEvento,
        ultimoId: ultimoId, cancelado: cancelado);
  }

  void _mudouCanal() {
    if (mounted) setState(() {});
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
      _streams = {};
      _canais.fecharTodos();
      _encerrarMotor();
      _carregar();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _relogio?.cancel();
    _reconexao?.cancel();
    _encerrarMotor();
    _agendador
      ..removeListener(_mudou)
      ..dispose();
    _pararMensagens();
    final rota = _rotaDaTelaCheia;
    if (rota != null) {
      // O visualizador saiu com a tela cheia aberta: a rota sai junto, depois deste quadro.
      scheduleMicrotask(() {
        if (rota.isActive) rota.navigator?.removeRoute(rota);
        SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
        _versaoDaTelaCheia.dispose();
      });
    } else {
      _versaoDaTelaCheia.dispose();
    }
    _canais
      ..removeListener(_mudouCanal)
      ..dispose();
    super.dispose();
  }

  /// Atualização automática pausada em segundo plano, e os canais de tempo real fechados; ao voltar, busca de novo e
  /// reabre os canais.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final ativo = state == AppLifecycleState.resumed;
    if (ativo == _emPrimeiroPlano) return;
    _emPrimeiroPlano = ativo;
    if (!ativo) _canais.fecharTodos();
    if (ativo && _publicacao != null) {
      setState(() {});
      _atualizar();
    }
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
      _prepararMotor();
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
        _prepararMotor();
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
      if (_guardar) unawaited(_cache!.gravarDados(releaseId, c.chave, r, clock.now()));
      return r;
    } catch (e) {
      if (e is ArchBoardProblem && e.code == streamWrongType && !_streams.contains(c.dataset) && mounted) {
        // Dataset de tempo real: daqui em diante, pelo canal.
        setState(() => _streams = {..._streams, c.dataset});
      }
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
    final agora = dataIso(clock.now());
    if (agora != _hoje) {
      setState(() => _hoje = agora);
    } else {
      _agendador.atualizar();
    }
  }

  /// Evento de um widget: o filtro cruzado (`interactions`) grava o `value` na variável ligada, e o mesmo valor de novo
  /// limpa; depois, o evento entra no blueprint, como no visualizador web.
  void _evento(DashboardWidget w, String evento, Object? valor, {DefinicaoDeWidget? definicao}) {
    // Controle ligado a variável (RFC-003, seção 4.1): `change` grava a variável como escolha do usuário; valor ausente
    // limpa a escolha.
    final ligada = w.props?['variable'];
    if (evento == 'change' && ligada is String && definicao?.categoria == 'control') {
      final v = _publicacao?.dashboard.variables?.where((v) => v.key == ligada).firstOrNull;
      definirVariavel(ligada, v?.type == 'number' && valor is String ? num.tryParse(valor) : valor);
      _motor?.eventoDeWidget(w.id, evento, valor);
      return;
    }
    final ligacoes = (w.interactions ?? const <Interaction>[]).where((i) => i.event == evento);
    if (ligacoes.isNotEmpty && valor != null) {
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
    _motor?.eventoDeWidget(w.id, evento, valor);
  }

  void _encerrarMotor() {
    _motor?.encerrar();
    _motor = null;
    _ocultos = {};
    _popups = [];
  }

  /// O motor da publicação na tela, com `blueprint.enabled`, `blueprint.max-steps` e os limites das expressões de
  /// `/settings/viewer`; sem nós ou com o blueprint desligado, nenhum.
  void _prepararMotor() {
    _encerrarMotor();
    final painel = _publicacao?.dashboard;
    if (painel == null || (painel.blueprint?.nodes ?? const []).isEmpty) return;
    if (_parametros['blueprint.enabled'] == false) return;
    int numero(String chave, int padrao) => switch (_parametros[chave]) { final num n => n.toInt(), _ => padrao };
    _motor = MotorDoBlueprint(
      painel,
      _EfeitosDoVisualizador(this),
      passos: numero('blueprint.max-steps', passosPadrao),
      limites: Limites(
        profundidade: numero('blueprint.max-expression-depth', limitesPadrao.profundidade),
        operacoes: numero('blueprint.max-expression-ops', limitesPadrao.operacoes),
        lista: numero('blueprint.max-list-size', limitesPadrao.lista),
      ),
      // Temporizador do blueprint pausado em segundo plano, como a atualização automática.
      iniciar: (aoTique, intervalo) => Timer.periodic(intervalo, (_) {
        if (_emPrimeiroPlano) aoTique();
      }),
    );
  }

  void _mudarVisibilidade(List<String> widgetIds, String modo) => setState(() {
        final proximos = {..._ocultos};
        for (final id in widgetIds) {
          final ocultar = modo == 'hide' || (modo == 'toggle' && !_ocultos.contains(id));
          ocultar ? proximos.add(id) : proximos.remove(id);
        }
        _ocultos = proximos;
      });

  void _abrirPopup(PedidoDePopup pedido) =>
      setState(() => _popups = [for (final p in _popups) if (p.noId != pedido.noId) p, pedido]);

  void _fecharPopup(String noId) {
    if (!_popups.any((p) => p.noId == noId)) return;
    setState(() => _popups = [for (final p in _popups) if (p.noId != noId) p]);
    // `closed` é um disparo novo, depois do que fechou o popup.
    scheduleMicrotask(() => _motor?.popupFechado(noId));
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
    final canvas = painel.layout.mode == 'canvas';
    if (!canvas && painel.layout.mode != 'grid') {
      return _Aviso(traducao('visualizador.modo-desconhecido', {'mode': painel.layout.mode}),
          icone: Icons.info_outline, chave: 'viewer-mode');
    }

    final valores = resolverValores(painel.variables, controle: _escolhas, doApp: widget.variables);
    final registro = widgetsNativos.com(widget.widgets);
    final semVersao = SemVersaoNativa.doParametro(_parametros['mobile.unsupported-widget']);
    bool exibir(DashboardWidget w) => registro.de(w.type) != null || semVersao == SemVersaoNativa.aviso;
    // Os de topo vão para o layout; os filhos de estruturas e os grupos de popup também pedem dados (ADR-022).
    final visiveis = (canvas ? widgetsDoCanvas(painel.widgets) : widgetsDaGrade(painel.widgets)).where(exibir).toList();
    final exibiveis = (canvas
            ? widgetsDoCanvas(painel.widgets, soDoTopo: false)
            : widgetsDaGrade(painel.widgets, soDoTopo: false))
        .where(exibir)
        .toList();

    final ligacoes = [
      for (final w in exibiveis)
        if (w.data != null && registro.de(w.type)?.usaDados != false && !_streams.contains(w.data!.dataset))
          (widgetId: w.id, dataset: w.data!.dataset, params: resolverParametros(w.data!.params, valores)),
    ];
    final chamadas = planejarChamadas(ligacoes);
    final chavePorWidget = {for (final c in chamadas) for (final id in c.widgetIds) id: c.chave};
    _valoresAtuais = valores;
    _chavePorWidget = chavePorWidget;
    _widgetsAtuais = painel.widgets;
    // Um canal por dataset de tempo real, identificado pelo primeiro widget que o usa.
    final widgetPorDataset = <String, String>{};
    for (final w in exibiveis) {
      final d = w.data?.dataset;
      if (d != null && _streams.contains(d)) widgetPorDataset.putIfAbsent(d, () => w.id);
    }
    // Sincroniza depois do quadro: o agendador avisa, e avisar durante o build não pode.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _agendador.sincronizar(chamadas);
      if (_emPrimeiroPlano) _canais.sincronizar(widgetPorDataset);
    });

    final tema = TemaDoPainel.resolver(painel.theme, Theme.of(context),
        claroDoApp: widget.temaClaro, escuroDoApp: widget.temaEscuro);
    final grade = canvas ? null : montarGrade(painel.layout, visiveis);
    final brutos = {
      for (final v in painel.variables ?? const <Variable>[])
        v.key: _escolhas[v.key] ?? widget.variables[v.key] ?? v.defaultValue,
    };
    final variavelPorChave = {for (final v in painel.variables ?? const <Variable>[]) v.key: v};

    /// Controle ligado a variável: o valor atual, as opções e o rótulo dela, como no web (o `button` mantém o próprio
    /// `value`).
    Map<String, Object?> extrasDoControle(DashboardWidget w, DefinicaoDeWidget? d) {
      final chave = w.props?['variable'];
      final v = chave is String ? variavelPorChave[chave] : null;
      if (d?.categoria != 'control' || v == null) return const {};
      return {
        'options': [for (final o in opcoesDaVariavel(v) ?? const <OpcaoDeFiltro>[]) {'value': o.valor, 'label': o.rotulo}],
        if (w.props?['label'] == null && v.extras['label'] != null) 'label': v.extras['label'],
        if (w.type != 'button') 'value': w.type == 'date-range' ? brutos[v.key] : valores[v.key],
      };
    }

    late Widget Function(DashboardWidget) celulaVisivel;

    /// Os filhos de uma estrutura no slot: grade interna com o breakpoint pela largura do pai, ou pixels relativos ao
    /// pai no canvas.
    Widget? filhosDe(String paiId, String? slot) {
      final filhos = [
        for (final w in exibiveis)
          if (w.parent?.id == paiId && (slot == null ? w.parent?.slot == null : w.parent?.slot == slot)) w,
      ];
      if (filhos.isEmpty) return null;
      final chave = ValueKey('children-$paiId${slot == null ? '' : '-$slot'}');
      if (canvas) return CanvasInterno(key: chave, itens: filhos, celula: celulaVisivel);
      final interna = montarGrade(painel.layout, filhos);
      return LayoutBuilder(
        key: chave,
        builder: (context, limites) => _Grade(
          grade: interna,
          breakpoint: interna.breakpointPara(limites.maxWidth),
          largura: limites.maxWidth,
          celula: (id) => celulaVisivel(filhos.firstWhere((w) => w.id == id)),
        ),
      );
    }

    final antigos = [
      for (final c in chamadas)
        if (_agendador.estado(c.chave) case Carregado(antigo: true, :final atualizadoEm)) atualizadoEm,
    ];

    Widget montarCelula(DashboardWidget w) {
      final chave = chavePorWidget[w.id];
      final dataset = w.data?.dataset;
      final tempoReal = dataset != null && _streams.contains(dataset);
      final definicao = registro.de(w.type);
      return _Celula(
        widget: w,
        definicao: definicao,
        extras: extrasDoControle(w, definicao),
        filhos: (slot) => filhosDe(w.id, slot),
        arquivo: widget.api.arquivo,
        abrirLink: widget.aoAbrirLink,
        recortes: widget.geojson,
        estado: chave == null ? null : _agendador.estado(chave),
        tempoReal: tempoReal,
        canal: tempoReal ? _canais.estado(dataset) : null,
        tentarDeNovo: chave == null ? null : () => _agendador.tentarDeNovo(chave),
        traducao: traducao,
        idioma: widget.idioma,
        tema: tema,
        aoEvento: (evento, valor) => _evento(w, evento, valor, definicao: definicao),
      );
    }

    // Oculto por `visibility`: o espaço fica no layout, sem toque e fora do leitor de tela.
    celulaVisivel = (DashboardWidget w) {
      final celula = montarCelula(w);
      return _ocultos.contains(w.id)
          ? Visibility(
              key: ValueKey('hidden-${w.id}'),
              visible: false,
              maintainSize: true,
              maintainAnimation: true,
              maintainState: true,
              child: celula)
          : celula;
    };

    Widget telaFixa() {
      final f = fundoDoPainel(painel.theme?.background, corDeHex);
      return TelaFixa(
        tela: Size((painel.layout.width ?? telaPadrao.width).toDouble(), (painel.layout.height ?? telaPadrao.height).toDouble()),
        ajuste: ajusteDe(painel.layout.fit),
        itens: visiveis,
        celula: celulaVisivel,
        fundo: f.gradiente == null ? (f.cor ?? tema.fundo) : null,
        gradiente: f.gradiente,
      );
    }

    Widget comTema(Widget filho) =>
        TemaDoPainelEscopo(tema: tema, child: Theme(data: tema.material, child: filho));

    Widget comPopups(Widget base) => _popups.isEmpty
        ? base
        : Stack(children: [
            Positioned.fill(child: base),
            for (final p in _popups)
              if (p is! PopupDeGrupo || painel.widgets.any((w) => w.id == p.widgetId))
                Positioned.fill(child: _popup(p, painel, tema, traducao, montarCelula)),
          ]);

    final Widget palco;
    if (grade != null) {
      palco = LayoutBuilder(builder: (context, limites) {
        final bp = grade.breakpointPara(limites.maxWidth);
        return _Grade(
          grade: grade,
          breakpoint: bp,
          largura: limites.maxWidth,
          celula: (id) => celulaVisivel(visiveis.firstWhere((w) => w.id == id)),
          raiz: true,
        );
      });
      _construirTelaCheia = null;
    } else {
      palco = Stack(children: [
        Positioned.fill(child: Align(alignment: Alignment.topCenter, child: telaFixa())),
        Positioned(
          top: 4,
          right: 4,
          child: IconButton(
            key: const ValueKey('canvas-fullscreen'),
            tooltip: traducao('visualizador.tela-cheia'),
            icon: const Icon(Icons.fullscreen),
            onPressed: _entrarEmTelaCheia,
          ),
        ),
      ]);
      // Na tela cheia, só o painel, centralizado; os filtros continuam com os valores escolhidos.
      _construirTelaCheia = (context) => comTema(comPopups(ColoredBox(
            key: const ValueKey('canvas-fullscreen-view'),
            color: Colors.black,
            child: Stack(children: [
              Positioned.fill(child: Center(child: telaFixa())),
              Positioned(
                top: 8,
                right: 8,
                child: SafeArea(
                  child: IconButton(
                    key: const ValueKey('canvas-fullscreen-exit'),
                    tooltip: traducao('visualizador.sair-tela-cheia'),
                    color: Colors.white70,
                    icon: const Icon(Icons.fullscreen_exit),
                    onPressed: () => Navigator.of(context).pop(),
                  ),
                ),
              ),
            ]),
          )));
      if (_rotaDaTelaCheia != null) {
        WidgetsBinding.instance.addPostFrameCallback((_) => _versaoDaTelaCheia.value++);
      }
    }

    final conteudo = comTema(ColoredBox(
      color: tema.fundo,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (antigos.isNotEmpty) _Offline(traducao, antigos.reduce((a, b) => a.isBefore(b) ? a : b), widget.idioma),
          BarraDeFiltros(
            painel: painel,
            valores: valores,
            brutos: brutos,
            definir: definirVariavel,
            hoje: clock.now(),
            traducao: traducao,
            idioma: widget.idioma,
          ),
          Expanded(child: palco),
        ],
      ),
    ));
    // Os popups também ficam no tema do painel: os widgets dentro deles leem o tema.
    return comTema(comPopups(conteudo));
  }

  /// Tela cheia do canvas (spec canvas-layout, "Exibição em tela cheia"): sem as barras do sistema, só o painel. O
  /// voltar do aparelho ou o botão saem.
  Future<void> _entrarEmTelaCheia() async {
    if (_rotaDaTelaCheia != null) return;
    final rota = PageRouteBuilder<void>(
      pageBuilder: (context, _, _) => ValueListenableBuilder<int>(
        valueListenable: _versaoDaTelaCheia,
        builder: (context, _, _) => _construirTelaCheia?.call(context) ?? const SizedBox.shrink(),
      ),
    );
    _rotaDaTelaCheia = rota;
    unawaited(SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky));
    await Navigator.of(context, rootNavigator: true).push(rota);
    if (!mounted) return;
    _rotaDaTelaCheia = null;
    unawaited(SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge));
    setState(() {});
  }

  Widget _popup(PedidoDePopup p, Dashboard painel, TemaDoPainel tema, Traducao traducao,
      Widget Function(DashboardWidget) montarCelula) {
    final grupo = p is PopupDeGrupo ? painel.widgets.firstWhere((w) => w.id == p.widgetId) : null;
    final titulo = textoNoIdioma(grupo?.props?['title'], widget.idioma) ?? traducao('visualizador.popup');
    return Stack(children: [
      ModalBarrier(dismissible: true, color: Colors.black54, onDismiss: () => _fecharPopup(p.noId)),
      Center(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Material(
            key: ValueKey('popup-${p.noId}'),
            color: tema.superficie,
            elevation: 8,
            borderRadius: BorderRadius.circular(12),
            clipBehavior: Clip.antiAlias,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 960, maxHeight: 720, minHeight: 160),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(children: [
                    Expanded(
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(16, 12, 8, 4),
                        child: Text(titulo, style: Theme.of(context).textTheme.titleMedium),
                      ),
                    ),
                    IconButton(
                      key: ValueKey('popup-close-${p.noId}'),
                      tooltip: traducao('visualizador.fechar-popup'),
                      icon: const Icon(Icons.close),
                      onPressed: () => _fecharPopup(p.noId),
                    ),
                  ]),
                  Flexible(
                    child: switch (p) {
                      PopupDeGrupo() => SizedBox(height: 320, child: montarCelula(grupo!)),
                      PopupDePainel(:final slot, :final variaveis) => SizedBox(
                          height: 560,
                          child: ArchBoardViewer(
                            api: widget.api,
                            slot: slot,
                            variables: variaveis,
                            idioma: widget.idioma,
                            mensagens: widget.mensagens,
                            widgets: widget.widgets,
                            temaClaro: widget.temaClaro,
                            temaEscuro: widget.temaEscuro,
                            guarda: widget.guarda,
                            aoNavegar: widget.aoNavegar,
                            aoAbrirLink: widget.aoAbrirLink,
                            geojson: widget.geojson,
                          ),
                        ),
                    },
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    ]);
  }
}

/// A grade no breakpoint ativo: colunas de largura igual, linhas de altura fixa, rolagem vertical.
class _Grade extends StatelessWidget {
  const _Grade({required this.grade, required this.breakpoint, required this.largura, required this.celula, this.raiz = false});
  final Grade grade;
  final String breakpoint;
  final double largura;
  final Widget Function(String id) celula;

  /// A grade do painel (e não a interna de uma estrutura).
  final bool raiz;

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
      key: raiz ? const ValueKey('archboard-grid') : null,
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
    this.tempoReal = false,
    this.canal,
    this.extras = const {},
    this.filhos,
    this.arquivo,
    this.abrirLink,
    this.recortes = const {},
  });

  final DashboardWidget widget;
  final DefinicaoDeWidget? definicao;
  final EstadoDaChamada? estado;

  /// O dataset é de tempo real: os dados vêm de [canal], e não de [estado].
  final bool tempoReal;
  final EstadoDoCanal? canal;
  final VoidCallback? tentarDeNovo;
  final Traducao traducao;
  final String idioma;
  final TemaDoPainel tema;
  final void Function(String evento, Object? valor) aoEvento;
  final Map<String, Object?> extras;
  final Widget? Function(String? slot)? filhos;
  final Future<Uint8List> Function(String id)? arquivo;
  final void Function(Uri link)? abrirLink;
  final Map<String, Object?> recortes;

  @override
  Widget build(BuildContext context) {
    final estilo = widget.style;
    // `group` (ADR-022) e telão sem moldura: sem fundo nem borda, salvo se o estilo pedir.
    final semMoldura = definicao?.semMoldura == true;
    return Semantics(
      container: true,
      identifier: 'cell-${widget.id}',
      child: Container(
        key: ValueKey('cell-${widget.id}'),
        clipBehavior: Clip.antiAlias,
        decoration: BoxDecoration(
          color: corDeHex(estilo?.background) ?? (semMoldura ? null : tema.superficie),
          border: semMoldura && estilo?.borderColor == null && estilo?.borderWidth == null
              ? null
              : Border.all(color: corDeHex(estilo?.borderColor) ?? tema.borda, width: (estilo?.borderWidth ?? 1).toDouble()),
          borderRadius: BorderRadius.circular((estilo?.radius ?? 8).toDouble()),
        ),
        child: _comIndicador(_conteudo(context)),
      ),
    );
  }

  /// Sinal do canal no canto do widget (ADR-011): verde ao vivo, âmbar reconectando, com anel quando a última entrega
  /// foi amostrada. O texto fica no rótulo acessível e na dica, como no web.
  Widget _comIndicador(Widget conteudo) {
    final c = canal;
    if (!tempoReal || definicao?.aceitaTempoReal != true || c == null || !c.recebido || c.situacao == SituacaoDoCanal.erro) {
      return conteudo;
    }
    final aoVivo = c.situacao == SituacaoDoCanal.conectado;
    final chave = aoVivo ? (c.amostrado ? 'widget.ao-vivo.amostrado' : 'widget.ao-vivo.conectado') : 'widget.ao-vivo.reconectando';
    final cor = aoVivo ? const Color(0xFF2F9E44) : const Color(0xFFF08C00);
    return Stack(children: [
      Positioned.fill(child: conteudo),
      Positioned(
        top: 6,
        right: 6,
        child: Tooltip(
          message: traducao(chave),
          child: Semantics(
            label: traducao(chave),
            liveRegion: true,
            child: Container(
              key: ValueKey('live-${widget.id}-${aoVivo ? 'connected' : 'reconnecting'}${c.amostrado ? '-sampled' : ''}'),
              width: 8,
              height: 8,
              decoration: BoxDecoration(
                color: cor,
                shape: BoxShape.circle,
                boxShadow: c.amostrado ? [BoxShadow(color: cor.withValues(alpha: 0.33), spreadRadius: 2)] : null,
              ),
            ),
          ),
        ),
      ),
    ]);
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
    if (tempoReal && !d.aceitaTempoReal) {
      // Só widget que aceita tempo real recebe os dados do canal (RFC-003, seção 3).
      return _Mensagem(traducao('widget.stream-unsupported'), tema: tema, icone: Icons.sensors_off);
    }
    if (d.usaDados && widget.data != null) {
      switch (tempoReal ? _doCanal(canal) : estado) {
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
                  widget: widget,
                  dados: dados,
                  papeis: papeis,
                  traducao: traducao,
                  idioma: idioma,
                  emitir: aoEvento,
                  extras: extras,
                  filhos: filhos ?? (_) => null,
                  arquivo: arquivo,
                  abrirLink: abrirLink,
                  recortes: recortes));
        } catch (_) {
          return _Mensagem(traducao('widget.erro.exibir'), tema: tema, icone: Icons.error_outline);
        }
      },
    );
  }
}

/// O estado do canal como estado de chamada. O canal não traz o contrato de saída: os campos são as chaves das linhas.
EstadoDaChamada? _doCanal(EstadoDoCanal? c) {
  if (c == null || (!c.recebido && c.situacao != SituacaoDoCanal.erro)) return const Carregando();
  if (c.situacao == SituacaoDoCanal.erro) return ComErro(c.erro ?? StateError('stream'), c.atualizadoEm ?? clock.now());
  final campos = c.linhas.isEmpty ? const <DataField>[] : [for (final k in c.linhas.last.keys) DataField(field: k)];
  return Carregado(DataResponse(fields: campos, rows: c.linhas), c.atualizadoEm ?? clock.now());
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

/// Os efeitos do blueprint sobre o visualizador.
class _EfeitosDoVisualizador implements EfeitosDoMotor {
  _EfeitosDoVisualizador(this._v);
  final _ArchBoardViewerState _v;

  @override
  Map<String, Object?> variaveis() => Map<String, Object?>.from(paraValor(_v._valoresAtuais) as Map? ?? const {});

  @override
  void definirVariavel(String chave, Object? valor) => _v.definirVariavel(chave, valor);

  @override
  void acaoDeWidget(String widgetId, String acao, Object? valor) {
    // Só `recarregar` vem do invólucro; ações próprias de widget nativo ainda não existem.
    final chave = _v._chavePorWidget[widgetId];
    if (acao == 'recarregar' && chave != null) _v._agendador.tentarDeNovo(chave);
  }

  @override
  void visibilidade(List<String> widgetIds, String modo) => _v._mudarVisibilidade(widgetIds, modo);

  @override
  void abrirPopup(PedidoDePopup pedido) => _v._abrirPopup(pedido);

  @override
  void fecharPopup(String noId) => _v._fecharPopup(noId);

  @override
  void navegar(PedidoDeNavegacao pedido) => _v.widget.aoNavegar?.call(pedido);

  @override
  void registrar(RegistroDoMotor registro) {}
}
