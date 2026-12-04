package tech.integrall.archboard.core.pacotes;

import java.util.List;
import java.util.Map;

/**
 * Resultado da importação (RFC-004, seção 5).
 *
 * @param copies         id do pacote para o id da cópia criada
 * @param renamedAssets  id do arquivo no pacote para o id novo (ADR-028, item 5)
 */
public record PackageImportResult(List<String> created, List<String> replaced, Map<String, String> copies, List<String> skipped,
                                  List<String> datasetsCreated, List<String> assetsCreated, Map<String, String> renamedAssets) {
}
