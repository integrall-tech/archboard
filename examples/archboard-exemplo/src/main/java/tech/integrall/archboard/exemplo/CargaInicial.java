package tech.integrall.archboard.exemplo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.conexao.ConnectionService;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/**
 * Carga do exemplo, ao subir: o ERP de demonstração, os datasets da plataforma e o painel fixo "Vendas do
 * mês" publicado para os dois tenants, no slot {@code home}. Com {@code exemplo.mqtt.url} configurado, também o
 * telão "Pedidos hoje" atualizado por MQTT, no slot {@code telao} (add-http-and-stream-datasets, saída
 * verificável). Idempotente: não repete o que já existe.
 */
@Component
public class CargaInicial implements ApplicationRunner {

    public static final String SLOT = "home";
    public static final String SLOT_TELAO = "telao";
    static final String TELAO = "Telão · pedidos ao vivo";
    static final List<String> TENANTS = List.of("aurora", "boreal");

    private final DataSource dataSource;
    private final DatasetService datasets;
    private final DashboardService dashboards;
    private final ConnectionService connections;
    private final TenantSettings settings;
    private final String mqtt;

    public CargaInicial(DataSource dataSource, DatasetService datasets, DashboardService dashboards, ConnectionService connections,
                        TenantSettings settings, @Value("${exemplo.mqtt.url:}") String mqtt) {
        this.dataSource = dataSource;
        this.datasets = datasets;
        this.dashboards = dashboards;
        this.connections = connections;
        this.settings = settings;
        this.mqtt = mqtt;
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
        if (!mqtt.isBlank()) {
            telaoMqtt(m, plataforma);
        }
    }

    /**
     * Telão com o contador "Pedidos hoje" por MQTT (ADR-011, ADR-025). Cada tenant tem a conexão "fabrica" com o
     * broker, que precisa estar nos hosts permitidos dele; as mensagens trazem o tenant no campo {@code tenant}.
     */
    private void telaoMqtt(JsonMapper m, Scope plataforma) throws IOException {
        String host = URI.create(mqtt).getHost();
        for (String tenant : TENANTS) {
            Scope admin = new Scope(tenant, "carga", Set.of(Roles.PLATFORM_ADMIN, Roles.DASH_ADMIN), Map.of());
            settings.set(admin, "http.allowed-hosts", m.readTree("[\"" + host + "\"]"));
            connections.save(admin, m.readTree("{\"key\": \"fabrica\", \"kind\": \"mqtt\", \"url\": \"" + mqtt + "\"}"));
        }
        datasets.savePlatform(plataforma, m.readTree(texto("exemplo/datasets/pedidos.ao-vivo.json")));
        String telao = texto("exemplo/telao-ao-vivo.json");
        for (String tenant : TENANTS) {
            Scope publicador = new Scope(tenant, "carga", Set.of(Roles.DASH_PUBLISHER), Map.of());
            if (dashboards.list(publicador).stream().noneMatch(d -> TELAO.equals(d.name()))) {
                var d = dashboards.create(publicador, telao);
                dashboards.publish(publicador, d.id(), List.of(new ReleaseTarget(SLOT_TELAO, Roles.DASH_VIEWER, null)));
            }
        }
    }

    private static String texto(String caminho) throws IOException {
        try (InputStream in = new ClassPathResource(caminho).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
