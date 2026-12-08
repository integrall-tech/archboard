/// Erro da API em `problem+json` (RFC 9457), como o servidor responde. O [code] é estável e é o que o código consulta;
/// [detail] já vem no idioma pedido em `Accept-Language`; os valores do erro chegam como [extensions].
class ArchBoardProblem implements Exception {
  ArchBoardProblem({
    required this.status,
    required this.code,
    this.title,
    this.detail,
    this.extensions = const {},
    this.cause,
  });

  /// O corpo `problem+json` de uma resposta de erro.
  factory ArchBoardProblem.fromBody(int status, Object? corpo) {
    final m = corpo is Map ? Map<String, dynamic>.from(corpo) : const <String, dynamic>{};
    return ArchBoardProblem(
      status: (m['status'] as num?)?.toInt() ?? status,
      code: m['code'] as String? ?? ClientError.http,
      title: m['title'] as String?,
      detail: m['detail'] as String?,
      extensions: {
        for (final e in m.entries)
          if (!_padrao.contains(e.key)) e.key: e.value,
      },
    );
  }

  static const _padrao = {'type', 'title', 'status', 'detail', 'instance', 'code'};

  /// 0 quando a requisição não chegou ao servidor.
  final int status;
  final String code;
  final String? title;
  final String? detail;

  /// Membros fora do padrão: os valores do erro (`dataset`, `action`, `type`...).
  final Map<String, dynamic> extensions;
  final Object? cause;

  @override
  String toString() => 'ArchBoardProblem($status, $code${detail == null ? '' : ': $detail'})';
}

/// Códigos dos erros que nascem no cliente, sem resposta `problem+json` do servidor (os mesmos do pacote React).
abstract final class ClientError {
  /// A requisição não chegou ao servidor.
  static const network = 'client.network';

  /// Resposta de erro que não é `problem+json`. Extensão: `status`.
  static const http = 'client.http';

  /// Resposta de sucesso com corpo que não é JSON.
  static const invalidResponse = 'client.invalid-response';
}
