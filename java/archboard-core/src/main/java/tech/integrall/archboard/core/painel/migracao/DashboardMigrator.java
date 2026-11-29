package tech.integrall.archboard.core.painel.migracao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import tech.integrall.archboard.core.painel.DashboardValidationException;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.painel.ViolationCodes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Leva um painel de qualquer versão anterior à atual, aplicando as migrações em sequência
 * (dashboard-model, requisito "Migração de formato na leitura").
 *
 * <p>Documento sem {@code schemaVersion} inteiro passa sem mudança: quem acusa é o validador. Versão
 * maior que a atual é recusada, porque o núcleo não sabe o que ela significa.
 */
public final class DashboardMigrator {

    private static final String FIELD = "schemaVersion";

    private final int currentVersion;
    private final List<FormatMigration> chain;

    /**
     * @param currentVersion versão atual do formato
     * @param migrations     uma migração para cada versão de 1 até {@code currentVersion - 1}, sem buracos
     */
    public DashboardMigrator(int currentVersion, List<FormatMigration> migrations) {
        if (currentVersion < 1) {
            throw new IllegalArgumentException("currentVersion < 1");
        }
        List<FormatMigration> ordered = new ArrayList<>(migrations);
        ordered.sort(Comparator.comparingInt(FormatMigration::fromVersion));
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).fromVersion() != i + 1) {
                throw new IllegalArgumentException("cadeia de migrações com buraco ou repetição na versão " + (i + 1));
            }
        }
        if (ordered.size() != currentVersion - 1) {
            throw new IllegalArgumentException(
                    "esperadas " + (currentVersion - 1) + " migrações, recebidas " + ordered.size());
        }
        this.currentVersion = currentVersion;
        this.chain = List.copyOf(ordered);
    }

    public int currentVersion() {
        return currentVersion;
    }

    /** Devolve uma cópia migrada; o documento recebido não é alterado. */
    public JsonNode migrate(JsonNode document) {
        if (!(document instanceof ObjectNode root)) {
            return document;
        }
        JsonNode versionNode = root.get(FIELD);
        if (versionNode == null || !versionNode.isIntegralNumber() || !versionNode.canConvertToInt()) {
            return document;
        }
        int version = versionNode.intValue();
        if (version == currentVersion) {
            return document;
        }
        String path = "$." + FIELD;
        if (version > currentVersion) {
            throw new DashboardValidationException(List.of(
                    Violation.of(path, ViolationCodes.UNSUPPORTED_VERSION, "current", currentVersion)));
        }
        if (version < 1) {
            throw new DashboardValidationException(List.of(
                    Violation.of(path, ViolationCodes.UNKNOWN_VERSION, "current", currentVersion)));
        }
        ObjectNode working = root.deepCopy();
        for (FormatMigration migration : chain.subList(version - 1, chain.size())) {
            working = migration.migrate(working);
            working.put(FIELD, migration.fromVersion() + 1);
        }
        return working;
    }
}
