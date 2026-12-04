package tech.integrall.archboard.server;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tech.integrall.archboard.core.contrato.ApiSuiteContract;

/**
 * A suíte de API comum contra o {@code archboard-server} de verdade (add-templates-packages-server, E.4): HTTP, Postgres
 * e JWT validado pelo JWKS do emissor. A mesma suíte roda contra a aplicação de exemplo.
 */
@SpringBootTest(classes = ArchBoardServerApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiNoServidorTest extends ApiSuiteContract {

    @DynamicPropertySource
    static void configuracao(DynamicPropertyRegistry r) {
        ServidorDeTeste.propriedades(r);
    }

    @Autowired
    Environment env;

    @Override
    protected String baseUrl() {
        return "http://localhost:" + env.getProperty("local.server.port");
    }

    @Override
    protected String authorization(Perfil perfil) {
        return switch (perfil) {
            case PUBLICADOR_A -> EmissorDeTeste.bearer("norte", "gil", List.of("DASH_PUBLISHER", "DASH_VIEWER"), b -> { });
            case LEITOR_A -> EmissorDeTeste.bearer("norte", "ana", List.of("DASH_VIEWER"), b -> { });
            case PUBLICADOR_B -> EmissorDeTeste.bearer("sul", "gina", List.of("DASH_PUBLISHER", "DASH_VIEWER"), b -> { });
        };
    }
}
