package tech.integrall.archboard.exemplo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/**
 * Carga do exemplo, ao subir: o ERP de demonstração, os datasets da plataforma e o painel fixo "Vendas do
 * mês" publicado para os dois tenants, no slot {@code home}. Idempotente: não repete o que já existe.
 */
@Component
public class CargaInicial implements ApplicationRunner {

    public static final String SLOT = "home";
    static final List<String> TENANTS = List.of("aurora", "boreal");

    private final DataSource dataSource;
    private final DatasetService datasets;
    private final DashboardService dashboards;

    public CargaInicial(DataSource dataSource, DatasetService datasets, DashboardService dashboards) {
        this.dataSource = dataSource;
        this.datasets = datasets;
        this.dashboards = dashboards;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        new ResourceDatabasePopulator(new ClassPathResource("exemplo/erp.sql")).execute(dataSource);

        JsonMapper m = JsonMapper.builder().build();
        Scope plataforma = new Scope(TENANTS.get(0), "carga", Set.of(Roles.PLATFORM_ADMIN), Map.of());
        for (String nome : List.of("vendas.por-vendedor.json", "vendas.por-familia.json")) {
            datasets.savePlatform(plataforma, m.readTree(texto("exemplo/datasets/" + nome)));
        }
        String painel = texto("exemplo/painel-vendas.json");
        for (String tenant : TENANTS) {
            Scope publicador = new Scope(tenant, "carga", Set.of(Roles.DASH_PUBLISHER), Map.of());
            if (dashboards.list(publicador).isEmpty()) {
                var d = dashboards.create(publicador, painel);
                dashboards.publish(publicador, d.id(), List.of(new ReleaseTarget(SLOT, Roles.DASH_VIEWER, null)));
            }
        }
    }

    private static String texto(String caminho) throws IOException {
        try (InputStream in = new ClassPathResource(caminho).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
