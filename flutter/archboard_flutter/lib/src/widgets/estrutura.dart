/// Estrutura (tarefa 3.4; ADR-022; RFC-003, seção 4.1): `container`, `group`, `tabs` e `carousel`, como os do web
/// (`widgets/estrutura`). Os filhos são widgets do painel com `parent` apontando para cá; o visualizador os desenha
/// numa grade interna (ou em pixels relativos ao pai, no canvas), pelo [ContextoDoWidget.filhos].
library;

import 'dart:async';

import 'package:flutter/material.dart';

import '../visualizador/tema.dart';
import 'contrato.dart';

/// Intervalo padrão do carrossel (RFC-003, seção 4.1).
const segundosDoCarrossel = 8;

/// Uma aba ou página: a chave do slot e o rótulo.
typedef Slot = ({String chave, String rotulo});

/// As abas (`tabs`) ou páginas (`pages`) declaradas, com o rótulo no idioma do app ou a chave.
List<Slot> slotsDe(ContextoDoWidget ctx, String prop) => [
      for (final s in (ctx.props[prop] is List ? ctx.props[prop] as List : const []))
        if (s is Map && s['key'] is String)
          (chave: s['key'] as String, rotulo: textoNoIdioma(s['label'], ctx.idioma) ?? s['key'] as String),
    ];

Widget _area(Widget? filhos) => filhos ?? const SizedBox.shrink();

// ── container e group ────────────────────────────────────────────────────────

Widget _container(BuildContext context, ContextoDoWidget ctx) {
  final tema = TemaDoPainelEscopo.of(context);
  final titulo = ctx.texto('title');
  return Padding(
    padding: const EdgeInsets.all(8),
    child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      if (titulo != null)
        Padding(
          padding: const EdgeInsets.only(bottom: 4),
          child: Text(titulo, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: tema.secundario, fontSize: 13)),
        ),
      Expanded(child: _area(ctx.filhos(null))),
    ]),
  );
}

Widget _grupo(BuildContext context, ContextoDoWidget ctx) => _area(ctx.filhos(null));

// ── tabs ─────────────────────────────────────────────────────────────────────

class _Abas extends StatefulWidget {
  const _Abas(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Abas> createState() => _AbasState();
}

/// Só a aba ativa é montada, como o `keepMounted={false}` do web.
class _AbasState extends State<_Abas> {
  String? _ativa;

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final abas = slotsDe(ctx, 'tabs');
    if (abas.isEmpty) return const SizedBox.shrink();
    final inicial = ctx.props['defaultTab'] is String ? ctx.props['defaultTab'] as String : null;
    final ativa = [_ativa, inicial].firstWhere((k) => k != null && abas.any((a) => a.chave == k), orElse: () => abas.first.chave)!;
    final indice = abas.indexWhere((a) => a.chave == ativa);
    final tema = TemaDoPainelEscopo.of(context);
    return Padding(
      padding: const EdgeInsets.all(8),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        DefaultTabController(
          key: ValueKey('tabs-${ctx.widget.id}-${abas.length}'),
          length: abas.length,
          initialIndex: indice,
          child: TabBar(
            isScrollable: true,
            tabAlignment: TabAlignment.start,
            labelColor: tema.primaria,
            unselectedLabelColor: tema.secundario,
            indicatorColor: tema.primaria,
            onTap: (i) => setState(() => _ativa = abas[i].chave),
            tabs: [for (final a in abas) Tab(key: ValueKey('tab-${ctx.widget.id}-${a.chave}'), text: a.rotulo, height: 36)],
          ),
        ),
        const SizedBox(height: 8),
        Expanded(child: KeyedSubtree(key: ValueKey('tab-panel-$ativa'), child: _area(ctx.filhos(ativa)))),
      ]),
    );
  }
}

Widget _abas(BuildContext context, ContextoDoWidget ctx) => _Abas(ctx);

// ── carousel ─────────────────────────────────────────────────────────────────

class _Carrossel extends StatefulWidget {
  const _Carrossel(this.ctx);
  final ContextoDoWidget ctx;

  @override
  State<_Carrossel> createState() => _CarrosselState();
}

/// Troca de página a cada `intervalSeconds`. Pausa com o botão, com o ponteiro em cima ou com o foco dentro (WCAG
/// 2.2.2); com as animações desligadas no aparelho, só troca pela pessoa.
class _CarrosselState extends State<_Carrossel> {
  var _indice = 0;
  var _pausado = false;
  var _emCima = false;
  Timer? _timer;
  Duration? _intervalo;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  void _programar(bool rodando, Duration intervalo, int paginas) {
    if (!rodando) {
      _timer?.cancel();
      _timer = null;
      _intervalo = null;
      return;
    }
    if (_timer != null && _intervalo == intervalo) return;
    _timer?.cancel();
    _intervalo = intervalo;
    _timer = Timer.periodic(intervalo, (_) {
      if (mounted) setState(() => _indice = (_indice + 1) % paginas);
    });
  }

  void _ir(int delta, int paginas) => setState(() => _indice = (_indice + delta + paginas) % paginas);

  @override
  Widget build(BuildContext context) {
    final ctx = widget.ctx;
    final tema = TemaDoPainelEscopo.of(context);
    final paginas = slotsDe(ctx, 'pages');
    final parado = MediaQuery.maybeDisableAnimationsOf(context) ?? false;
    final s = ctx.props['intervalSeconds'] is num ? (ctx.props['intervalSeconds'] as num).toInt() : segundosDoCarrossel;
    final rodando = !parado && !_pausado && !_emCima && paginas.length > 1;
    _programar(rodando, Duration(seconds: s < 1 ? 1 : s), paginas.length);
    if (paginas.isEmpty) return const SizedBox.shrink();
    final i = _indice.clamp(0, paginas.length - 1);
    final pagina = paginas[i];
    Widget botao(String chave, String rotulo, IconData icone, VoidCallback acao, {bool? marcado}) => IconButton(
          key: ValueKey('carousel-${ctx.widget.id}-$chave'),
          visualDensity: VisualDensity.compact,
          iconSize: 18,
          color: tema.secundario,
          tooltip: ctx.traducao(rotulo),
          isSelected: marcado,
          icon: Icon(icone),
          onPressed: acao,
        );
    return MouseRegion(
      onEnter: (_) => setState(() => _emCima = true),
      onExit: (_) => setState(() => _emCima = false),
      child: Focus(
        canRequestFocus: false,
        skipTraversal: true,
        onFocusChange: (f) => setState(() => _emCima = f),
        child: Semantics(
          container: true,
          label: ctx.traducao('widget.carrossel.papel'),
          child: Padding(
            padding: const EdgeInsets.all(8),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Expanded(
                child: Semantics(
                  liveRegion: !rodando,
                  child: KeyedSubtree(key: ValueKey('carousel-page-${pagina.chave}'), child: _area(ctx.filhos(pagina.chave))),
                ),
              ),
              if (paginas.length > 1)
                Row(mainAxisAlignment: MainAxisAlignment.center, children: [
                  botao('prev', 'widget.carrossel.anterior', Icons.chevron_left, () => _ir(-1, paginas.length)),
                  Text(ctx.traducao('widget.carrossel.pagina', {'n': '${i + 1}', 'total': '${paginas.length}'}),
                      style: TextStyle(color: tema.secundario, fontSize: 12)),
                  botao('next', 'widget.carrossel.proxima', Icons.chevron_right, () => _ir(1, paginas.length)),
                  if (!parado)
                    botao('pause', _pausado ? 'widget.carrossel.continuar' : 'widget.carrossel.pausar',
                        _pausado ? Icons.play_arrow : Icons.pause, () => setState(() => _pausado = !_pausado),
                        marcado: _pausado),
                ]),
            ]),
          ),
        ),
      ),
    );
  }
}

Widget _carrossel(BuildContext context, ContextoDoWidget ctx) => _Carrossel(ctx);

const _categoria = 'structure';

/// As estruturas com versão nativa.
const estrutura = [
  DefinicaoDeWidget(tipo: 'container', usaDados: false, categoria: _categoria, construir: _container),
  DefinicaoDeWidget(tipo: 'group', usaDados: false, categoria: _categoria, semMoldura: true, construir: _grupo),
  DefinicaoDeWidget(tipo: 'tabs', usaDados: false, categoria: _categoria, construir: _abas),
  DefinicaoDeWidget(tipo: 'carousel', usaDados: false, categoria: _categoria, construir: _carrossel),
];
