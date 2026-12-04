package tech.integrall.archboard.core.pacotes;

import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * Pacote lido e conferido: manifesto, painéis por id (JSON como veio), definições de dataset por chave e arquivos por id.
 */
public record PackageContents(int formatVersion, String editorVersion, String exportedAt, Map<String, String> dashboards,
                              Map<String, JsonNode> datasets, Map<String, PackageAsset> assets) {
}
