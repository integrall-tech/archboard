package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Toda chave de tenant do catálogo tem rótulo na tela de parâmetros, nos três idiomas (CLAUDE.md, "Idiomas"). A
 * tela gerada do catálogo mostra {@code parametros.chave.<chave>}; sem ele, aparece a chave crua.
 */
class RotulosDosParametrosTest {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"pt-BR", "en-US", "es"})
    void todaChaveDeTenantTemRotulo(String idioma) throws IOException {
        JsonNode mensagens = JsonMapper.builder().build().readTree(
                Files.readString(Path.of("../../web/archboard-react/src/i18n/mensagens/" + idioma + ".json")));
        List<String> semRotulo = SettingsCatalog.all().stream()
                .filter(k -> k.level() == SettingLevel.TENANT && !k.secret())
                .map(SettingKey::key)
                .filter(k -> !mensagens.has("parametros.chave." + k))
                .toList();
        assertThat(semRotulo).as("chaves sem rótulo em " + idioma).isEmpty();
    }
}
