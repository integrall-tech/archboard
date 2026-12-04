package tech.integrall.archboard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Postgres, emissor JWT e arquivos da aplicação web compartilhados pelos testes do servidor no ar. */
final class ServidorDeTeste {

    static final String CHAVE_DE_INCORPORACAO = "chave-de-teste-com-mais-de-32-bytes-0123456789";
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");
    static final Path WEB;

    static {
        POSTGRES.start();
        try {
            WEB = Files.createTempDirectory("archboard-web");
            Files.writeString(WEB.resolve("index.html"), "<!doctype html><div id=\"raiz\"></div>");
            Files.writeString(WEB.resolve("embed.html"), "<!doctype html><div id=\"raiz\" data-pagina=\"embed\"></div>");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ServidorDeTeste() {
    }

    static void propriedades(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("archboard.server.jwt.issuers", () -> EmissorDeTeste.ISS);
        r.add("archboard.server.oidc.issuer", () -> EmissorDeTeste.ISS);
        r.add("archboard.server.oidc.client-id", () -> "archboard-web");
        r.add("archboard.embed.signing-key", () -> CHAVE_DE_INCORPORACAO);
        r.add("ARCHBOARD_WEB_DIR", WEB::toString);
    }
}
