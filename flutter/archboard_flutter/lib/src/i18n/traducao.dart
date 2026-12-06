import 'mensagens.g.dart';

/// O idioma padrão, o mesmo do pacote React.
const idiomaPadrao = 'pt-BR';

/// Os idiomas com mensagens no pacote.
final idiomasDisponiveis = mensagens.keys.toList(growable: false);

/// A cadeia de idiomas para um pedido, como no React: o exato, a língua, qualquer variante da mesma língua e o padrão.
List<String> cadeiaDeIdiomas(String idioma, [List<String>? disponiveis]) {
  final lista = disponiveis ?? idiomasDisponiveis;
  final cadeia = <String>[];
  void por(String? l) {
    if (l != null && lista.contains(l) && !cadeia.contains(l)) cadeia.add(l);
  }

  final lingua = idioma.split('-').first.toLowerCase();
  por(idioma);
  por(lingua);
  for (final l in lista) {
    if (l.split('-').first.toLowerCase() == lingua) por(l);
  }
  por(idiomaPadrao);
  return cadeia;
}

/// Traduz as chaves do visualizador no idioma do app, com os valores entre chaves (`{type}`). As mensagens do app
/// ([doApp]) têm precedência sobre as do pacote em cada idioma da cadeia.
class Traducao {
  Traducao(String idioma, {Map<String, Map<String, String>> doApp = const {}})
      : _camadas = [
          for (final l in cadeiaDeIdiomas(idioma, {...mensagens.keys, ...doApp.keys}.toList())) ...[
            ?doApp[l],
            ?mensagens[l],
          ],
        ];

  final List<Map<String, String>> _camadas;

  /// A mensagem da chave com os valores; chave sem mensagem volta como está, para aparecer e ser corrigida.
  String call(String chave, [Map<String, Object?> valores = const {}]) {
    for (final camada in _camadas) {
      final m = camada[chave];
      if (m != null) {
        return m.replaceAllMapped(RegExp(r'\{(\w+)\}'), (g) => valores.containsKey(g[1]) ? '${valores[g[1]]}' : g[0]!);
      }
    }
    return chave;
  }
}
