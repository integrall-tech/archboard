package tech.integrall.archboard.core.painel;

import java.util.List;
import tech.integrall.archboard.core.painel.migracao.DashboardMigrator;
import tech.integrall.archboard.core.painel.migracao.FormatMigration;
import tech.integrall.archboard.core.painel.modelo.Dashboard;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Leitura e gravação do documento de painel (ADR-012).
 *
 * <p>Na leitura: interpreta o JSON, migra para a versão atual, valida e devolve o modelo. Na
 * gravação: escreve sempre na versão atual. Campos que o esquema não define atravessam a leitura e a
 * gravação sem perda.
 */
public final class DashboardFormat {

    /** Versão atual do formato do painel. Muda só com nova versão do esquema e nova migração. */
    public static final int CURRENT_VERSION = 1;

    /** Migrações de formato. Vazia enquanto só existe a versão 1. */
    private static final List<FormatMigration> MIGRATIONS = List.of();

    private final DashboardMigrator migrator;
    private final DashboardValidator validator;

    public DashboardFormat() {
        this(new DashboardMigrator(CURRENT_VERSION, MIGRATIONS));
    }

    /** Para testes com cadeia de migrações própria. */
    DashboardFormat(DashboardMigrator migrator) {
        this.migrator = migrator;
        this.validator = new DashboardValidator(migrator.currentVersion());
    }

    /**
     * Lê, migra e valida um painel.
     *
     * @throws DashboardValidationException se o documento não for JSON, tiver versão desconhecida ou
     *                                      não passar na validação
     */
    public Dashboard read(String json) {
        return validated(migrate(parse(json)));
    }

    /** Valida um painel já na forma de árvore, depois de migrá-lo. */
    public Dashboard read(JsonNode document) {
        return validated(migrate(document));
    }

    /** Escreve na versão atual. */
    public String write(Dashboard dashboard) {
        dashboard.setSchemaVersion(migrator.currentVersion());
        return DashboardValidator.STRICT_MAPPER.writeValueAsString(dashboard);
    }

    /** Árvore JSON na versão atual, para quem guarda o documento (por exemplo, em coluna JSONB). */
    public JsonNode toTree(Dashboard dashboard) {
        dashboard.setSchemaVersion(migrator.currentVersion());
        return DashboardValidator.STRICT_MAPPER.valueToTree(dashboard);
    }

    public int currentVersion() {
        return migrator.currentVersion();
    }

    private JsonNode migrate(JsonNode document) {
        return migrator.migrate(document);
    }

    private Dashboard validated(JsonNode document) {
        DashboardValidator.Result result = validator.validate(document);
        if (!result.valid()) {
            throw new DashboardValidationException(result.violations());
        }
        return result.dashboard();
    }

    private static JsonNode parse(String json) {
        try {
            return DashboardValidator.STRICT_MAPPER.readTree(json);
        } catch (JacksonException e) {
            throw new DashboardValidationException(List.of(Violation.of(JsonPath.ROOT, ViolationCodes.MALFORMED_JSON)));
        }
    }
}
