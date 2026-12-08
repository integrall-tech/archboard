import '../modelo/painel.g.dart';

/// Uma publicação: o documento do painel congelado e os datasets que ele usa (RFC-004, seção 3).
class Release {
  const Release({
    required this.id,
    required this.dashboardId,
    required this.number,
    required this.datasets,
    required this.document,
    this.publishedAt,
  });

  factory Release.fromJson(Map<String, dynamic> json) => Release(
        id: json['id'] as String,
        dashboardId: json['dashboardId'] as String,
        number: (json['number'] as num).toInt(),
        datasets: [for (final d in (json['datasets'] as List? ?? const [])) d as String],
        document: Map<String, dynamic>.from(json['document'] as Map),
        publishedAt: json['publishedAt'] as String?,
      );

  final String id;
  final String dashboardId;
  final int number;
  final List<String> datasets;

  /// O JSON do painel como veio: o visualizador confere a `schemaVersion` antes de ler (spec flutter-viewer).
  final Map<String, dynamic> document;
  final String? publishedAt;

  /// O painel lido; só depois de conferida a versão do esquema.
  Dashboard get dashboard => Dashboard.fromJson(document);

  Map<String, dynamic> toJson() => {
        'id': id,
        'dashboardId': dashboardId,
        'number': number,
        'datasets': datasets,
        'document': document,
        if (publishedAt != null) 'publishedAt': publishedAt,
      };
}

/// Pedido de dados: só chaves e parâmetros. Nunca SQL, URL, credencial, tenant ou usuário (ADR-007).
class DataRequest {
  const DataRequest({required this.releaseId, required this.widgetId, required this.dataset, this.params = const {}});

  final String releaseId;
  final String widgetId;
  final String dataset;
  final Map<String, Object?> params;

  Map<String, dynamic> toJson() => {
        'releaseId': releaseId,
        'widgetId': widgetId,
        'dataset': dataset,
        if (params.isNotEmpty) 'params': params,
      };
}

/// Um campo da resposta de dados.
class DataField {
  const DataField({required this.field, this.type, this.unit});

  factory DataField.fromJson(Map<String, dynamic> json) =>
      DataField(field: json['field'] as String, type: json['type'] as String?, unit: json['unit'] as String?);

  final String field;
  final String? type;
  final String? unit;

  Map<String, dynamic> toJson() => {'field': field, 'type': type, 'unit': unit};
}

/// A resposta de dados de um widget.
class DataResponse {
  const DataResponse({required this.fields, required this.rows, this.cached = false, this.truncated = false, this.generatedAt});

  factory DataResponse.fromJson(Map<String, dynamic> json) {
    final meta = json['meta'] is Map ? Map<String, dynamic>.from(json['meta'] as Map) : const <String, dynamic>{};
    return DataResponse(
      fields: [for (final f in (json['fields'] as List? ?? const [])) DataField.fromJson(Map<String, dynamic>.from(f as Map))],
      rows: [for (final r in (json['rows'] as List? ?? const [])) Map<String, dynamic>.from(r as Map)],
      cached: meta['cached'] as bool? ?? false,
      truncated: meta['truncated'] as bool? ?? false,
      generatedAt: meta['generatedAt'] as String?,
    );
  }

  final List<DataField> fields;
  final List<Map<String, dynamic>> rows;
  final bool cached;
  final bool truncated;
  final String? generatedAt;

  /// O campo pelo nome, ou nulo.
  DataField? field(String nome) {
    for (final f in fields) {
      if (f.field == nome) return f;
    }
    return null;
  }

  Map<String, dynamic> toJson() => {
        'fields': [for (final f in fields) f.toJson()],
        'rows': rows,
        'meta': {'cached': cached, 'truncated': truncated, 'generatedAt': generatedAt},
      };
}

/// O canal de tempo real de um widget numa publicação: o widget identifica o canal no servidor, que confere se ele usa
/// o dataset (RFC-002, seção 8). Só chaves, como em [DataRequest].
class CanalDeTempoReal {
  const CanalDeTempoReal({required this.releaseId, required this.widgetId, required this.dataset});

  final String releaseId;
  final String widgetId;
  final String dataset;
}
