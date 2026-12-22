package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.mensagem.Messages;

/** Textos do servidor nos três idiomas (RFC-001, seção 5; spec configuration, "Mensagens no idioma da requisição"). */
class MensagensTest {

    private final Messages mensagens = new Messages(List.of("pt-BR", "en-US", "es"), "pt-BR");

    // Cenário: Requisição sem idioma.
    @Test
    void semAcceptLanguageValeOIdiomaPadrao() {
        assertThat(mensagens.choose(null)).isEqualTo(Locale.forLanguageTag("pt-BR"));
        assertThat(mensagens.choose("")).isEqualTo(Locale.forLanguageTag("pt-BR"));
        assertThat(mensagens.choose("de-DE")).isEqualTo(Locale.forLanguageTag("pt-BR"));
    }

    @Test
    void escolheOIdiomaPedidoOuDaMesmaLingua() {
        assertThat(mensagens.choose("en-US,pt;q=0.5")).isEqualTo(Locale.forLanguageTag("en-US"));
        assertThat(mensagens.choose("es-AR")).isEqualTo(Locale.forLanguageTag("es"));
        assertThat(mensagens.choose("pt")).isEqualTo(Locale.forLanguageTag("pt-BR"));
    }

    @Test
    void textoCitaOsValores() {
        Map<String, Object> p = Map.of("key", "data.max-rows", "ceiling", 50000, "ceilingKey", "data.max-rows-ceiling");

        assertThat(mensagens.text("setting.above-ceiling", p, Locale.forLanguageTag("pt-BR")))
                .isEqualTo("O valor de data.max-rows não pode passar de 50000 (data.max-rows-ceiling).");
        assertThat(mensagens.text("setting.above-ceiling", p, Locale.forLanguageTag("es")))
                .contains("no puede superar 50000");
    }

    @Test
    void osTresIdiomasTemAsMesmasChaves() throws IOException {
        Properties pt = ler("pt_BR");
        assertThat(ler("en_US").stringPropertyNames()).isEqualTo(pt.stringPropertyNames());
        assertThat(ler("es").stringPropertyNames()).isEqualTo(pt.stringPropertyNames());
    }

    @Test
    void todoCodigoDeErroDeParametroTemTexto() throws IOException {
        Properties pt = ler("pt_BR");
        for (String code : List.of(SettingException.UNKNOWN_KEY, SettingException.INVALID_VALUE,
                SettingException.BELOW_MINIMUM, SettingException.NOT_ALLOWED, SettingException.ABOVE_CEILING,
                SettingException.BELOW_FLOOR, SettingException.NOT_TENANT_LEVEL)) {
            assertThat(pt).containsKeys(code, code + ".title");
        }
    }

    @Test
    void todoCodigoDeErroDeclaradoTemTextoETitulo() throws Exception {
        Properties pt = ler("pt_BR");
        List<Class<?>> comCodigos = List.of(SettingException.class,
                tech.integrall.archboard.core.dados.execucao.DataQueryException.class,
                tech.integrall.archboard.core.dados.catalogo.DatasetCatalogException.class,
                tech.integrall.archboard.core.dados.conexao.ConnectionException.class,
                tech.integrall.archboard.core.seguranca.SecretUnavailableException.class,
                tech.integrall.archboard.core.dados.sql.SqlRejectedException.class,
                tech.integrall.archboard.core.assistente.AssistantException.class,
                tech.integrall.archboard.core.arquivos.AssetException.class,
                tech.integrall.archboard.core.templates.TemplateException.class,
                tech.integrall.archboard.core.pacotes.PackageException.class,
                tech.integrall.archboard.core.incorporacao.EmbedException.class,
                tech.integrall.archboard.core.agenda.ScheduleException.class);
        for (Class<?> c : comCodigos) {
            for (java.lang.reflect.Field f : c.getFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) {
                    String code = (String) f.get(null);
                    assertThat(pt).as(c.getSimpleName() + "." + f.getName()).containsKeys(code, code + ".title");
                }
            }
        }
        for (String code : List.of("resource.not-found", "permission.denied", "scope.unauthenticated",
                "dashboard.invalid", "dataset.invalid", "dashboard.publication.rejected", "request.invalid")) {
            assertThat(pt).containsKeys(code, code + ".title");
        }
    }

    private static Properties ler(String sufixo) throws IOException {
        Properties p = new Properties();
        try (InputStream in = MensagensTest.class.getResourceAsStream(
                "/tech/integrall/archboard/core/mensagem/mensagens_" + sufixo + ".properties")) {
            p.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        }
        return p;
    }
}
