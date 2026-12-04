package tech.integrall.archboard.core.pacotes;

import java.util.List;

/**
 * Relatório da análise do pacote (RFC-004, seção 5), antes de gravar qualquer coisa.
 *
 * @param missingDatasets chaves usadas pelos painéis que não existem no tenant nem vêm no pacote
 * @param migrations      painéis com {@code schemaVersion} anterior, que serão migrados
 */
public record PackageReport(int formatVersion, String editorVersion, String exportedAt, List<DashboardItem> dashboards,
                            List<DatasetItem> datasets, List<String> missingDatasets, List<AssetItem> assets, int migrations) {

    /** Painel do pacote: {@code new} ou {@code conflict} (já existe no tenant com esse id). */
    public record DashboardItem(String id, String name, int schemaVersion, String status, String existingName) {
    }

    /**
     * Dataset do pacote: {@code create} (será criado), {@code exists} (já existe; não é sobrescrito) ou
     * {@code not-allowed} (quem importa não cria datasets).
     */
    public record DatasetItem(String key, String status, String connection, boolean connectionMissing) {
    }

    /** Arquivo do pacote: {@code new}, {@code same} (mesmo conteúdo já no tenant) ou {@code renamed} (id novo, ADR-028). */
    public record AssetItem(String id, String mediaType, long size, String status) {
    }
}
