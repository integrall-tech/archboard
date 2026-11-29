package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Spec configuration, requisito "Invariantes de segurança sem chave de configuração" (tarefa 5.5). Lista
 * das invariantes: constituição, invariantes de segurança 1 a 8; ADR-015, "O que não vira parâmetro".
 */
class CatalogoSemInvariantesTest {

    /** Cada invariante e os termos que denunciariam uma chave para desligá-la. */
    private static final List<Pattern> INVARIANTES = List.of(
            // 1. isolamento por tenant
            Pattern.compile("(^|\\.)(tenant|isolation|isolamento|multi-tenant)(\\.|-)?(enabled|disabled|off|filter|check|isolation)"),
            // 2. escopo vindo do servidor
            Pattern.compile("(^|\\.)scope(\\.|-)"),
            Pattern.compile("client-(scope|tenant|user)"),
            // 3. navegador sem SQL, URL ou credencial
            Pattern.compile("(client|browser|raw|free)-?(sql|url|credential|query)"),
            Pattern.compile("(^|\\.)sql\\.(client|raw|free|text)"),
            // 4. segredos não saem do servidor
            Pattern.compile("secret.*(expose|return|log|plain|api)"),
            // 5. painéis sem JavaScript de autor
            Pattern.compile("(^|[.-])(script|scripts|javascript|eval|js)([.-]|$)"),
            // 6. IA que só propõe
            Pattern.compile("(assistant|ai)\\.(apply|auto-apply|publish|write)"),
            // 7. LGPD: dados de tenant não saem sem opção do tenant — a opção existe e é do tenant
            //    (assistant.send-data-samples, padrão desligado); nenhuma chave de instalação a força.
            Pattern.compile("(force|always)-?(send|share)"),
            // 8. datasets sem escrita no banco de origem: só a inspeção de privilégios tem chave
            Pattern.compile("(read-?only|readonly)-?(transaction|tx)|(allow|enable)-?(write|writes)"));

    @Test
    void nenhumaChaveDoCatalogoDesligaUmaInvariante() {
        for (SettingKey<?> key : SettingsCatalog.all()) {
            for (Pattern invariante : INVARIANTES) {
                assertThat(invariante.matcher(key.key()).find())
                        .as("%s parece desligar uma invariante (%s)", key.key(), invariante.pattern())
                        .isFalse();
            }
        }
    }

    // Cenário: Transação somente leitura sem chave.
    @Test
    void soAInspecaoDePrivilegiosTemChaveNaoATransacao() {
        assertThat(SettingsCatalog.all()).extracting(SettingKey::key)
                .filteredOn(k -> k.contains("readonly") || k.contains("read-only"))
                .containsExactly("data.require-readonly-user");
    }

    @Test
    void envioDeDadosAoModeloEDoTenantEDesligadoPorPadrao() {
        assertThat(SettingsCatalog.ASSISTANT_SEND_DATA_SAMPLES.level()).isEqualTo(SettingLevel.TENANT);
        assertThat(SettingsCatalog.ASSISTANT_SEND_DATA_SAMPLES.defaultValue()).isFalse();
    }

    @Test
    void oTesteAcusaUmaChaveProibida() {
        // Prova de que os padrões pegam o que devem: chaves inventadas que desligariam invariantes.
        List<String> proibidas = List.of("tenant.isolation", "scope.client", "sql.raw", "secrets.expose-in-api",
                "script.enabled", "widgets.allow-js", "assistant.auto-apply", "data.readonly-transaction");
        for (String chave : proibidas) {
            assertThat(INVARIANTES.stream().anyMatch(p -> p.matcher(chave).find())).as(chave).isTrue();
        }
    }
}
