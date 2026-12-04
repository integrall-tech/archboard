package tech.integrall.archboard.core.assistente;

import java.util.Map;
import java.util.Objects;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.configuracao.SettingKey;
import tech.integrall.archboard.core.configuracao.SettingValidator;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;

/**
 * {@code assistant.connection} só aponta para uma conexão {@code llm} do tenant, com segredo (ADR-026, adendo,
 * item 7). Outro tipo, conexão inexistente ou sem segredo é recusado ao gravar o parâmetro.
 */
public final class AssistantConnectionValidator implements SettingValidator {

    /** Conexão do assistente inexistente, de outro tipo ou sem segredo. */
    public static final String INVALID = "assistant.connection.invalid";

    private final ConnectionStore connections;

    public AssistantConnectionValidator(ConnectionStore connections) {
        this.connections = Objects.requireNonNull(connections, "connections");
    }

    @Override
    public void check(String tenantId, SettingKey<?> key, Object value) {
        if (key != SettingsCatalog.ASSISTANT_CONNECTION || value == null || value.toString().isBlank()) {
            return;
        }
        String name = value.toString();
        var c = connections.find(tenantId, name)
                .orElseThrow(() -> new SettingException(INVALID, Map.of("key", key.key(), "connection", name, "reason", "not-found")));
        if (c.kind() != ConnectionKind.LLM) {
            throw new SettingException(INVALID, Map.of("key", key.key(), "connection", name, "reason", "kind", "kind", c.kind().value()));
        }
        if (c.secret() == null) {
            throw new SettingException(INVALID, Map.of("key", key.key(), "connection", name, "reason", "no-secret"));
        }
    }
}
