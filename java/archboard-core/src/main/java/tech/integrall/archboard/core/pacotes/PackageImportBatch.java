package tech.integrall.archboard.core.pacotes;

import java.util.List;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;

/**
 * O que a importação grava, já validado e decidido pelo {@link PackageService} (ADR-028, item 1).
 *
 * @param inserts      painéis novos (id do pacote ou id novo da cópia); id já existente faz o lote inteiro falhar
 * @param replacements rascunho novo de painéis existentes (mesmo id); publicações e versões ficam
 * @param datasets     definições de dataset do tenant a criar
 * @param assets       arquivos a criar
 */
public record PackageImportBatch(List<DashboardDraft> inserts, List<DashboardDraft> replacements, List<DatasetWrite> datasets,
                                 List<AssetWrite> assets) {

    public PackageImportBatch {
        inserts = List.copyOf(inserts);
        replacements = List.copyOf(replacements);
        datasets = List.copyOf(datasets);
        assets = List.copyOf(assets);
    }

    /** Definição de dataset do tenant, no JSON validado. */
    public record DatasetWrite(String key, String definitionJson, String actor, java.time.Instant at) {
    }

    public record AssetWrite(StoredAsset asset, byte[] content) {
    }
}
