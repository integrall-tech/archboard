package tech.integrall.archboard.exemplo;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tech.integrall.archboard.core.contrato.ApiSuiteContract;

/**
 * A suíte de API comum contra a aplicação de exemplo, que embarca o starter (spec packaging, "Mesma API nos dois
 * modos"; add-templates-packages-server, E.4). A mesma suíte roda contra o archboard-server.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiNoExemploTest extends ApiSuiteContract {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    Environment env;

    @Override
    protected String baseUrl() {
        return "http://localhost:" + env.getProperty("local.server.port");
    }

    /** Os tokens fixos do exemplo (TokensFixosScopeResolver). */
    @Override
    protected String authorization(Perfil perfil) {
        return "Bearer " + switch (perfil) {
            case PUBLICADOR_A -> "aurora-gestor";
            case LEITOR_A -> "aurora-estagiario";
            case PUBLICADOR_B -> "boreal-gestor";
        };
    }
}
