package tech.integrall.archboard.core.pacotes;

/**
 * Grava a importação de um pacote, tudo ou nada (ADR-028). A implementação padrão ({@code archboard-jpa}) usa uma
 * transação do banco; outra precisa passar na suíte de contrato. Sem implementação, a importação responde
 * {@code package.import.unavailable}.
 */
public interface PackageImportStore {

    /** @throws RuntimeException qualquer falha; nada do lote fica gravado */
    void importAll(String tenantId, PackageImportBatch batch);
}
