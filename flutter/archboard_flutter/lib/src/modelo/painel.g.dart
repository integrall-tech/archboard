// Gerado de schema/painel/dashboard.v1.schema.json por schema/gerar-tipos-dart.mjs. Não edite à mão:
// altere o esquema e rode "npm run gerar" em schema/.
//
// ignore_for_file: use_null_aware_elements

/// Esquema canônico do painel, schemaVersion 1 (ADR-012, RFC-003 seção 2).
/// Campos que o esquema não define são permitidos e preservados na gravação (ADR-012, item 5); por isso nenhum objeto declara additionalProperties false.
class Dashboard {
  const Dashboard({
    required this.schemaVersion,
    this.id,
    required this.name,
    required this.layout,
    this.theme,
    this.refresh,
    this.variables,
    this.filters,
    required this.widgets,
    this.blueprint,
    this.extras = const {},
  });

  /// Versão do formato.
  /// O núcleo migra na leitura e grava sempre na versão atual.
  final int schemaVersion;

  /// Identificador do painel.
  /// Atribuído pelo servidor na criação; por isso não é obrigatório no documento.
  final String? id;
  final String name;
  final Layout layout;
  final DashboardTheme? theme;
  final Refresh? refresh;
  final List<Variable>? variables;
  final List<Filter>? filters;
  final List<DashboardWidget> widgets;
  final Blueprint? blueprint;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'schemaVersion',
    'id',
    'name',
    'layout',
    'theme',
    'refresh',
    'variables',
    'filters',
    'widgets',
    'blueprint',
  };

  factory Dashboard.fromJson(Map<String, dynamic> json) => Dashboard(
    schemaVersion: (json['schemaVersion'] as num).toInt(),
    id: json['id'] == null ? null : json['id'] as String,
    name: json['name'] as String,
    layout: Layout.fromJson(Map<String, dynamic>.from(json['layout'] as Map)),
    theme: json['theme'] == null
        ? null
        : DashboardTheme.fromJson(
            Map<String, dynamic>.from(json['theme'] as Map),
          ),
    refresh: json['refresh'] == null
        ? null
        : Refresh.fromJson(Map<String, dynamic>.from(json['refresh'] as Map)),
    variables: json['variables'] == null
        ? null
        : [
            for (final i in (json['variables'] as List))
              Variable.fromJson(Map<String, dynamic>.from(i as Map)),
          ],
    filters: json['filters'] == null
        ? null
        : [
            for (final i in (json['filters'] as List))
              Filter.fromJson(Map<String, dynamic>.from(i as Map)),
          ],
    widgets: [
      for (final i in (json['widgets'] as List))
        DashboardWidget.fromJson(Map<String, dynamic>.from(i as Map)),
    ],
    blueprint: json['blueprint'] == null
        ? null
        : Blueprint.fromJson(
            Map<String, dynamic>.from(json['blueprint'] as Map),
          ),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'schemaVersion': schemaVersion,
    if (id != null) 'id': id!,
    'name': name,
    'layout': layout.toJson(),
    if (theme != null) 'theme': theme!.toJson(),
    if (refresh != null) 'refresh': refresh!.toJson(),
    if (variables != null)
      'variables': [for (final i in variables!) i.toJson()],
    if (filters != null) 'filters': [for (final i in filters!) i.toJson()],
    'widgets': [for (final i in widgets) i.toJson()],
    if (blueprint != null) 'blueprint': blueprint!.toJson(),
  };
}

/// Modo de layout (ADR-004).
/// Campos de grade valem com mode grid; de tela fixa, com mode canvas.
class Layout {
  const Layout({
    required this.mode,
    this.columns,
    this.rowHeight,
    this.gap,
    this.breakpoints,
    this.width,
    this.height,
    this.fit,
    this.extras = const {},
  });

  final String mode;
  final int? columns;
  final int? rowHeight;
  final int? gap;
  final Breakpoints? breakpoints;
  final int? width;
  final int? height;

  /// Ajuste da tela fixa na exibição: contain amplia sem cortar, cover cobre cortando, stretch estica.
  final String? fit;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'mode',
    'columns',
    'rowHeight',
    'gap',
    'breakpoints',
    'width',
    'height',
    'fit',
  };

  factory Layout.fromJson(Map<String, dynamic> json) => Layout(
    mode: json['mode'] as String,
    columns: json['columns'] == null ? null : (json['columns'] as num).toInt(),
    rowHeight: json['rowHeight'] == null
        ? null
        : (json['rowHeight'] as num).toInt(),
    gap: json['gap'] == null ? null : (json['gap'] as num).toInt(),
    breakpoints: json['breakpoints'] == null
        ? null
        : Breakpoints.fromJson(
            Map<String, dynamic>.from(json['breakpoints'] as Map),
          ),
    width: json['width'] == null ? null : (json['width'] as num).toInt(),
    height: json['height'] == null ? null : (json['height'] as num).toInt(),
    fit: json['fit'] == null ? null : json['fit'] as String,
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'mode': mode,
    if (columns != null) 'columns': columns!,
    if (rowHeight != null) 'rowHeight': rowHeight!,
    if (gap != null) 'gap': gap!,
    if (breakpoints != null) 'breakpoints': breakpoints!.toJson(),
    if (width != null) 'width': width!,
    if (height != null) 'height': height!,
    if (fit != null) 'fit': fit!,
  };
}

/// Larguras de quebra da grade, em pixels.
class Breakpoints {
  const Breakpoints({
    this.lg,
    this.md,
    this.sm,
    this.xs,
    this.extras = const {},
  });

  final int? lg;
  final int? md;
  final int? sm;
  final int? xs;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'lg', 'md', 'sm', 'xs'};

  factory Breakpoints.fromJson(Map<String, dynamic> json) => Breakpoints(
    lg: json['lg'] == null ? null : (json['lg'] as num).toInt(),
    md: json['md'] == null ? null : (json['md'] as num).toInt(),
    sm: json['sm'] == null ? null : (json['sm'] as num).toInt(),
    xs: json['xs'] == null ? null : (json['xs'] as num).toInt(),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (lg != null) 'lg': lg!,
    if (md != null) 'md': md!,
    if (sm != null) 'sm': sm!,
    if (xs != null) 'xs': xs!,
  };
}

class DashboardTheme {
  const DashboardTheme({
    this.scheme,
    this.palette,
    this.background,
    this.extras = const {},
  });

  final String? scheme;
  final String? palette;

  /// Fundo do painel.
  /// O formato é definido pelo pacote add-free-canvas; aqui é livre.
  final Object? background;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'scheme', 'palette', 'background'};

  factory DashboardTheme.fromJson(Map<String, dynamic> json) => DashboardTheme(
    scheme: json['scheme'] == null ? null : json['scheme'] as String,
    palette: json['palette'] == null ? null : json['palette'] as String,
    background: json['background'],
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (scheme != null) 'scheme': scheme!,
    if (palette != null) 'palette': palette!,
    if (background != null) 'background': background!,
  };
}

/// Intervalo de atualização.
/// O mínimo do tenant (data.min-refresh) é conferido na gravação pelo núcleo, não pelo esquema.
class Refresh {
  const Refresh({this.intervalSeconds, this.extras = const {}});

  final int? intervalSeconds;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'intervalSeconds'};

  factory Refresh.fromJson(Map<String, dynamic> json) => Refresh(
    intervalSeconds: json['intervalSeconds'] == null
        ? null
        : (json['intervalSeconds'] as num).toInt(),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (intervalSeconds != null) 'intervalSeconds': intervalSeconds!,
  };
}

class Variable {
  const Variable({
    required this.key,
    required this.type,
    this.defaultValue,
    this.extras = const {},
  });

  final String key;
  final String type;
  final Object? defaultValue;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'key', 'type', 'default'};

  factory Variable.fromJson(Map<String, dynamic> json) => Variable(
    key: json['key'] as String,
    type: json['type'] as String,
    defaultValue: json['default'],
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'key': key,
    'type': type,
    if (defaultValue != null) 'default': defaultValue!,
  };
}

class Filter {
  const Filter({
    required this.id,
    required this.variable,
    required this.targets,
    this.extras = const {},
  });

  final String id;
  final String variable;
  final List<String> targets;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'id', 'variable', 'targets'};

  factory Filter.fromJson(Map<String, dynamic> json) => Filter(
    id: json['id'] as String,
    variable: json['variable'] as String,
    targets: [for (final i in (json['targets'] as List)) i as String],
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'id': id,
    'variable': variable,
    'targets': List<Object?>.of(targets),
  };
}

class DashboardWidget {
  const DashboardWidget({
    required this.id,
    required this.type,
    required this.typeVersion,
    this.name,
    required this.placement,
    this.data,
    this.props,
    this.style,
    this.locked,
    this.hidden,
    this.popupOnly,
    this.parent,
    this.interactions,
    this.extras = const {},
  });

  final String id;
  final String type;
  final int typeVersion;
  final String? name;
  final Placement placement;
  final WidgetData? data;

  /// Propriedades do tipo de widget, versionadas por typeVersion (ADR-012).
  final Map<String, dynamic>? props;
  final WidgetStyle? style;
  final bool? locked;
  final bool? hidden;

  /// Grupo que só aparece aberto por um nó popup do blueprint (RFC-004, seção 1.3).
  final bool? popupOnly;
  final WidgetParent? parent;
  final List<Interaction>? interactions;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'id',
    'type',
    'typeVersion',
    'name',
    'placement',
    'data',
    'props',
    'style',
    'locked',
    'hidden',
    'popupOnly',
    'parent',
    'interactions',
  };

  factory DashboardWidget.fromJson(
    Map<String, dynamic> json,
  ) => DashboardWidget(
    id: json['id'] as String,
    type: json['type'] as String,
    typeVersion: (json['typeVersion'] as num).toInt(),
    name: json['name'] == null ? null : json['name'] as String,
    placement: Placement.fromJson(
      Map<String, dynamic>.from(json['placement'] as Map),
    ),
    data: json['data'] == null
        ? null
        : WidgetData.fromJson(Map<String, dynamic>.from(json['data'] as Map)),
    props: json['props'] == null
        ? null
        : Map<String, dynamic>.from(json['props'] as Map),
    style: json['style'] == null
        ? null
        : WidgetStyle.fromJson(Map<String, dynamic>.from(json['style'] as Map)),
    locked: json['locked'] == null ? null : json['locked'] as bool,
    hidden: json['hidden'] == null ? null : json['hidden'] as bool,
    popupOnly: json['popupOnly'] == null ? null : json['popupOnly'] as bool,
    parent: json['parent'] == null
        ? null
        : WidgetParent.fromJson(
            Map<String, dynamic>.from(json['parent'] as Map),
          ),
    interactions: json['interactions'] == null
        ? null
        : [
            for (final i in (json['interactions'] as List))
              Interaction.fromJson(Map<String, dynamic>.from(i as Map)),
          ],
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'id': id,
    'type': type,
    'typeVersion': typeVersion,
    if (name != null) 'name': name!,
    'placement': placement.toJson(),
    if (data != null) 'data': data!.toJson(),
    if (props != null) 'props': props!,
    if (style != null) 'style': style!.toJson(),
    if (locked != null) 'locked': locked!,
    if (hidden != null) 'hidden': hidden!,
    if (popupOnly != null) 'popupOnly': popupOnly!,
    if (parent != null) 'parent': parent!.toJson(),
    if (interactions != null)
      'interactions': [for (final i in interactions!) i.toJson()],
  };
}

/// Posição do widget.
/// Em grid, células por breakpoint; em canvas, pixels, rotação e empilhamento (ADR-004).
class Placement {
  const Placement({
    this.lg,
    this.md,
    this.sm,
    this.xs,
    this.x,
    this.y,
    this.w,
    this.h,
    this.rotation,
    this.z,
    this.extras = const {},
  });

  final GridCell? lg;
  final GridCell? md;
  final GridCell? sm;
  final GridCell? xs;
  final int? x;
  final int? y;
  final int? w;
  final int? h;
  final double? rotation;
  final int? z;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'lg',
    'md',
    'sm',
    'xs',
    'x',
    'y',
    'w',
    'h',
    'rotation',
    'z',
  };

  factory Placement.fromJson(Map<String, dynamic> json) => Placement(
    lg: json['lg'] == null
        ? null
        : GridCell.fromJson(Map<String, dynamic>.from(json['lg'] as Map)),
    md: json['md'] == null
        ? null
        : GridCell.fromJson(Map<String, dynamic>.from(json['md'] as Map)),
    sm: json['sm'] == null
        ? null
        : GridCell.fromJson(Map<String, dynamic>.from(json['sm'] as Map)),
    xs: json['xs'] == null
        ? null
        : GridCell.fromJson(Map<String, dynamic>.from(json['xs'] as Map)),
    x: json['x'] == null ? null : (json['x'] as num).toInt(),
    y: json['y'] == null ? null : (json['y'] as num).toInt(),
    w: json['w'] == null ? null : (json['w'] as num).toInt(),
    h: json['h'] == null ? null : (json['h'] as num).toInt(),
    rotation: json['rotation'] == null
        ? null
        : (json['rotation'] as num).toDouble(),
    z: json['z'] == null ? null : (json['z'] as num).toInt(),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (lg != null) 'lg': lg!.toJson(),
    if (md != null) 'md': md!.toJson(),
    if (sm != null) 'sm': sm!.toJson(),
    if (xs != null) 'xs': xs!.toJson(),
    if (x != null) 'x': x!,
    if (y != null) 'y': y!,
    if (w != null) 'w': w!,
    if (h != null) 'h': h!,
    if (rotation != null) 'rotation': rotation!,
    if (z != null) 'z': z!,
  };
}

class GridCell {
  const GridCell({
    required this.x,
    required this.y,
    required this.w,
    required this.h,
    this.extras = const {},
  });

  final int x;
  final int y;
  final int w;
  final int h;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'x', 'y', 'w', 'h'};

  factory GridCell.fromJson(Map<String, dynamic> json) => GridCell(
    x: (json['x'] as num).toInt(),
    y: (json['y'] as num).toInt(),
    w: (json['w'] as num).toInt(),
    h: (json['h'] as num).toInt(),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {...extras, 'x': x, 'y': y, 'w': w, 'h': h};
}

/// Ligação do widget a um dataset do catálogo.
/// Só a chave e o mapeamento; nunca SQL, URL ou credencial (ADR-007).
class WidgetData {
  const WidgetData({
    required this.dataset,
    this.params,
    this.mapping,
    this.extras = const {},
  });

  final String dataset;
  final Map<String, dynamic>? params;
  final Map<String, String>? mapping;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'dataset', 'params', 'mapping'};

  factory WidgetData.fromJson(Map<String, dynamic> json) => WidgetData(
    dataset: json['dataset'] as String,
    params: json['params'] == null
        ? null
        : Map<String, dynamic>.from(json['params'] as Map),
    mapping: json['mapping'] == null
        ? null
        : Map<String, String>.from(json['mapping'] as Map),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'dataset': dataset,
    if (params != null) 'params': params!,
    if (mapping != null) 'mapping': mapping!,
  };
}

/// Interações por blueprint (RFC-004, seção 1.3; ADR-008): nós e ligações.
/// Expressões na linguagem restrita (docs/referencia/linguagem-de-expressoes.md).
class Blueprint {
  const Blueprint({this.nodes, this.edges, this.extras = const {}});

  final List<BlueprintNode>? nodes;
  final List<BlueprintEdge>? edges;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'nodes', 'edges'};

  factory Blueprint.fromJson(Map<String, dynamic> json) => Blueprint(
    nodes: json['nodes'] == null
        ? null
        : [
            for (final i in (json['nodes'] as List))
              BlueprintNode.fromJson(Map<String, dynamic>.from(i as Map)),
          ],
    edges: json['edges'] == null
        ? null
        : [
            for (final i in (json['edges'] as List))
              BlueprintEdge.fromJson(Map<String, dynamic>.from(i as Map)),
          ],
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (nodes != null) 'nodes': [for (final i in nodes!) i.toJson()],
    if (edges != null) 'edges': [for (final i in edges!) i.toJson()],
  };
}

/// Widget pai de estrutura (tabs, container, group, carousel).
/// O filho fica na grade interna do pai (ADR-022).
/// Pai existente, de estrutura, sem ciclo, até 3 níveis e slot declarado são regras do núcleo.
class WidgetParent {
  const WidgetParent({required this.id, this.slot, this.extras = const {}});

  final String id;

  /// Chave da aba (tabs) ou da página (carousel).
  final String? slot;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'id', 'slot'};

  factory WidgetParent.fromJson(Map<String, dynamic> json) => WidgetParent(
    id: json['id'] as String,
    slot: json['slot'] == null ? null : json['slot'] as String,
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'id': id,
    if (slot != null) 'slot': slot!,
  };
}

/// Filtro cruzado sem blueprint: o evento do widget grava o valor na variável (RFC-004, seção 1.2).
class Interaction {
  const Interaction({
    required this.event,
    required this.variable,
    this.extras = const {},
  });

  final String event;
  final String variable;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'event', 'variable'};

  factory Interaction.fromJson(Map<String, dynamic> json) => Interaction(
    event: json['event'] as String,
    variable: json['variable'] as String,
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'event': event,
    'variable': variable,
  };
}

/// Estilo por widget: cada chave só sobrescreve o que o painel define (RFC-003, seção 4.1).
class WidgetStyle {
  const WidgetStyle({
    this.background,
    this.borderColor,
    this.borderWidth,
    this.radius,
    this.padding,
    this.textColor,
    this.showTitle,
    this.extras = const {},
  });

  final String? background;
  final String? borderColor;
  final int? borderWidth;
  final int? radius;
  final int? padding;
  final String? textColor;
  final bool? showTitle;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'background',
    'borderColor',
    'borderWidth',
    'radius',
    'padding',
    'textColor',
    'showTitle',
  };

  factory WidgetStyle.fromJson(Map<String, dynamic> json) => WidgetStyle(
    background: json['background'] == null
        ? null
        : json['background'] as String,
    borderColor: json['borderColor'] == null
        ? null
        : json['borderColor'] as String,
    borderWidth: json['borderWidth'] == null
        ? null
        : (json['borderWidth'] as num).toInt(),
    radius: json['radius'] == null ? null : (json['radius'] as num).toInt(),
    padding: json['padding'] == null ? null : (json['padding'] as num).toInt(),
    textColor: json['textColor'] == null ? null : json['textColor'] as String,
    showTitle: json['showTitle'] == null ? null : json['showTitle'] as bool,
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    if (background != null) 'background': background!,
    if (borderColor != null) 'borderColor': borderColor!,
    if (borderWidth != null) 'borderWidth': borderWidth!,
    if (radius != null) 'radius': radius!,
    if (padding != null) 'padding': padding!,
    if (textColor != null) 'textColor': textColor!,
    if (showTitle != null) 'showTitle': showTitle!,
  };
}

/// Nó do blueprint.
/// A configuração depende de kind; o núcleo confere ao salvar e ao publicar.
class BlueprintNode {
  const BlueprintNode({
    required this.id,
    required this.kind,
    required this.x,
    required this.y,
    this.ref,
    this.expr,
    this.key,
    this.intervalSeconds,
    this.targets,
    this.target,
    this.extras = const {},
  });

  final String id;
  final Object kind;
  final double x;
  final double y;

  /// widget e stream: id do widget.
  final String? ref;

  /// Expressão na linguagem restrita.
  final String? expr;

  /// variable: chave da variável global.
  final String? key;

  /// timer: intervalo, no mínimo data.min-refresh.
  final int? intervalSeconds;

  /// visibility: ids dos widgets.
  final List<String>? targets;
  final BlueprintTarget? target;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'id',
    'kind',
    'x',
    'y',
    'ref',
    'expr',
    'key',
    'intervalSeconds',
    'targets',
    'target',
  };

  factory BlueprintNode.fromJson(Map<String, dynamic> json) => BlueprintNode(
    id: json['id'] as String,
    kind: json['kind'],
    x: (json['x'] as num).toDouble(),
    y: (json['y'] as num).toDouble(),
    ref: json['ref'] == null ? null : json['ref'] as String,
    expr: json['expr'] == null ? null : json['expr'] as String,
    key: json['key'] == null ? null : json['key'] as String,
    intervalSeconds: json['intervalSeconds'] == null
        ? null
        : (json['intervalSeconds'] as num).toInt(),
    targets: json['targets'] == null
        ? null
        : [for (final i in (json['targets'] as List)) i as String],
    target: json['target'] == null
        ? null
        : BlueprintTarget.fromJson(
            Map<String, dynamic>.from(json['target'] as Map),
          ),
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {
    ...extras,
    'id': id,
    'kind': kind,
    'x': x,
    'y': y,
    if (ref != null) 'ref': ref!,
    if (expr != null) 'expr': expr!,
    if (key != null) 'key': key!,
    if (intervalSeconds != null) 'intervalSeconds': intervalSeconds!,
    if (targets != null) 'targets': List<Object?>.of(targets!),
    if (target != null) 'target': target!.toJson(),
  };
}

/// popup: grupo (popupOnly) ou painel por slot; navigate: rota do hospedeiro ou painel por slot.
class BlueprintTarget {
  const BlueprintTarget({
    required this.type,
    this.ref,
    this.slot,
    this.route,
    this.params,
    this.variables,
    this.extras = const {},
  });

  final Object type;
  final String? ref;
  final String? slot;
  final String? route;
  final Map<String, String>? params;
  final Map<String, String>? variables;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {
    'type',
    'ref',
    'slot',
    'route',
    'params',
    'variables',
  };

  factory BlueprintTarget.fromJson(Map<String, dynamic> json) =>
      BlueprintTarget(
        type: json['type'],
        ref: json['ref'] == null ? null : json['ref'] as String,
        slot: json['slot'] == null ? null : json['slot'] as String,
        route: json['route'] == null ? null : json['route'] as String,
        params: json['params'] == null
            ? null
            : Map<String, String>.from(json['params'] as Map),
        variables: json['variables'] == null
            ? null
            : Map<String, String>.from(json['variables'] as Map),
        extras: {
          for (final e in json.entries)
            if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
        },
      );

  Map<String, dynamic> toJson() => {
    ...extras,
    'type': type,
    if (ref != null) 'ref': ref!,
    if (slot != null) 'slot': slot!,
    if (route != null) 'route': route!,
    if (params != null) 'params': params!,
    if (variables != null) 'variables': variables!,
  };
}

/// Ligação de uma porta de saída a uma porta de entrada: "nó:porta".
class BlueprintEdge {
  const BlueprintEdge({
    required this.from,
    required this.to,
    this.extras = const {},
  });

  final String from;
  final String to;

  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação
  /// (ADR-012, item 5).
  final Map<String, dynamic> extras;

  static const _conhecidas = {'from', 'to'};

  factory BlueprintEdge.fromJson(Map<String, dynamic> json) => BlueprintEdge(
    from: json['from'] as String,
    to: json['to'] as String,
    extras: {
      for (final e in json.entries)
        if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,
    },
  );

  Map<String, dynamic> toJson() => {...extras, 'from': from, 'to': to};
}
