package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.DataRequest;
import tech.integrall.archboard.core.dados.DataResponse;
import tech.integrall.archboard.core.dados.DataService;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetService;
import tech.integrall.archboard.core.dados.conexao.ConnectionException;
import tech.integrall.archboard.core.dados.conexao.ConnectionProbe;
import tech.integrall.archboard.core.dados.conexao.ConnectionService;
import tech.integrall.archboard.core.dados.conexao.ConnectionView;
import tech.integrall.archboard.core.dados.definicao.DatasetType;
import tech.integrall.archboard.core.dados.execucao.ConnectionHandle;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.SqlDatasetExecutor;
import tech.integrall.archboard.core.dados.execucao.StaticDatasetExecutor;
import tech.integrall.archboard.core.dados.sql.SqlDialect;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.painel.DashboardService;
import tech.integrall.archboard.core.painel.Violation;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tech.integrall.archboard.core.seguranca.SecretUnavailableException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spec data-access contra PostgreSQL 15 (tarefas 4.2, 4.5, 4.6, 4.8 a 4.12; e os testes obrigatórios da
 * RFC-002, seção 9). O "ERP" é o schema {@code erp} do mesmo contêiner, lido por um usuário só de leitura.
 */
class DadosNoPostgresTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String CHAVE = "k1:" + Base64.getEncoder().encodeToString(new byte[32]);
    private static DataSource admin;

    private final ArchBoardPersistence persistence = PostgresDeTeste.persistence();
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    private final Clock relogio = Clock.systemUTC();
    private final InstallationSettings instalacao = InstallationSettings.from(Map.of("settings.cache-ttl", "0s",
            "data.max-list-size", "3"));
    private final JpaTenantSettingStore parametros = new JpaTenantSettingStore(persistence);
    private final TenantSettings configuracao = new TenantSettings(new DefaultSettingsProvider(parametros, instalacao, relogio),
            instalacao, permissoes, auditoria, relogio, List.of());
    private final AesGcmSecretCipher cifra = new AesGcmSecretCipher(CHAVE);
    private final JpaConnectionStore conexoes = new JpaConnectionStore(persistence);
    private final PooledConnectionRegistry registro = new PooledConnectionRegistry(conexoes, cifra, 2,
            java.time.Duration.ofMinutes(1));
    private final ConnectionService cadastro = new ConnectionService(conexoes, cifra, ConnectionProbe.driverManager(),
            permissoes, configuracao, auditoria, relogio, List.of(registro::evict));
    private final DatasetService catalogo = new DatasetService(new JpaDatasetStore(persistence), List.of(), registro,
            permissoes, configuracao, auditoria, relogio);
    private final DashboardService paineis = new DashboardService(new JpaDashboardStore(persistence), permissoes,
            auditoria, new DashboardFormat(), configuracao, relogio, List.of(catalogo));
    private final DataService dados = new DataService(paineis, new DashboardFormat(), catalogo,
            Map.of(DatasetType.SQL, new SqlDatasetExecutor(registro, 3), DatasetType.STATIC, new StaticDatasetExecutor()),
            permissoes, configuracao, new InMemoryCacheStore(relogio), auditoria, relogio);

    private static Scope escopo(String tenant, String user, Map<String, Object> atributos, String... papeis) {
        return new Scope(tenant, user, Set.of(papeis), atributos);
    }

    private static final Scope ROOT_A = escopo("tenant-a", "root", Map.of(), Roles.PLATFORM_ADMIN, Roles.DASH_PUBLISHER);
    private static final Scope ROOT_B = escopo("tenant-b", "root", Map.of(), Roles.PLATFORM_ADMIN, Roles.DASH_PUBLISHER);

    @BeforeAll
    static void prepararErp() throws SQLException {
        admin = PostgresDeTeste.dataSource();
        PostgresDeTeste.persistence();
        executa("drop schema if exists erp cascade",
                "create schema erp",
                "create table erp.vendedor (tenant_id text, id text, nome text)",
                "create table erp.pedido (tenant_id text, vendedor_id text, filial text, data date, valor numeric(12,2))",
                "insert into erp.vendedor values ('tenant-a','v1','Ana Prado'), ('tenant-a','v2','Bruno Tavares'),"
                        + " ('tenant-b','v1','Zeca do B')",
                "insert into erp.pedido values"
                        + " ('tenant-a','v1','mga','2026-11-10',100), ('tenant-a','v1','ldb','2026-11-11',50),"
                        + " ('tenant-a','v2','mga','2026-11-12',70), ('tenant-b','v1','mga','2026-11-10',999)",
                "do $$ begin if not exists (select from pg_roles where rolname = 'leitor') then"
                        + " create role leitor login password 'senha-leitor'; end if;"
                        + " if not exists (select from pg_roles where rolname = 'escritor') then"
                        + " create role escritor login password 'senha-escritor'; end if; end $$",
                "grant usage on schema erp to leitor, escritor",
                "grant select on all tables in schema erp to leitor, escritor",
                "grant insert, delete on erp.pedido to escritor");
    }

    @BeforeEach
    void limpar() {
        PostgresDeTeste.limpar();
    }

    @AfterEach
    void fecharPools() {
        registro.close();
    }

    private static void executa(String... sqls) throws SQLException {
        try (Connection c = admin.getConnection(); Statement s = c.createStatement()) {
            for (String sql : sqls) {
                s.execute(sql);
            }
        }
    }

    private static String url() {
        return ((PGSimpleDataSource) admin).getUrl();
    }

    private static JsonNode json(String s) {
        return MAPPER.readTree(s);
    }

    private ConnectionView conectar(Scope s, String usuario) {
        return cadastro.save(s, json("{\"key\": \"erp-leitura\", \"type\": \"sql\", \"jdbcUrl\": \"" + url()
                + "\", \"username\": \"" + usuario + "\", \"password\": \"senha-" + usuario + "\"}"));
    }

    /** O dataset da RFC-002, seção 2, com bypass para GESTOR. */
    private static final String VENDAS_POR_VENDEDOR = """
            {"key": "vendas.por-vendedor", "name": "Vendas por vendedor", "type": "sql", "connection": "erp-leitura",
             "scope": {"tenant": "required", "user": "by-attribute", "attribute": "vendedorId", "bypassRoles": ["GESTOR"]},
             "params": [{"name": "periodo", "type": "dateRange", "required": true}, {"name": "filial", "type": "string"}],
             "definition": {"sql": "select v.nome as vendedor, sum(p.valor) as total from erp.pedido p join erp.vendedor v on v.id = p.vendedor_id and v.tenant_id = p.tenant_id where p.tenant_id = :tenantId and p.data between :periodo.inicio and :periodo.fim and (:filial is null or p.filial = :filial) and (:scope.vendedorId is null or p.vendedor_id = :scope.vendedorId) group by v.nome order by total desc"},
             "output": [{"field": "vendedor", "type": "string", "role": "dimension"},
                        {"field": "total", "type": "number", "role": "measure", "unit": "BRL", "format": "currency"}]}
            """;

    private static final String PERIODO = "{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}}";

    private static String painel(String dataset) {
        return "{\"schemaVersion\": 1, \"name\": \"Vendas\", \"layout\": {\"mode\": \"grid\", \"columns\": 24,"
                + " \"rowHeight\": 16, \"gap\": 8, \"breakpoints\": {}}, \"widgets\": [{\"id\": \"w7\", \"type\": \"ranking\","
                + " \"typeVersion\": 1, \"placement\": {\"lg\": {\"x\": 0, \"y\": 0, \"w\": 12, \"h\": 8}},"
                + " \"data\": {\"dataset\": \"" + dataset + "\"}}]}";
    }

    /** Conexão, dataset e painel no tenant; devolve o id do painel. */
    private String montar(Scope root, String datasetJson) {
        conectar(root, "leitor");
        catalogo.save(root, json(datasetJson));
        return paineis.create(root, painel(json(datasetJson).path("key").asString())).id();
    }

    private DataResponse consulta(Scope s, String painel, String dataset, String params) {
        return dados.query(s, new DataRequest(null, painel, "w7", dataset, params == null ? null : json(params)));
    }

    // ---------------------------------------------------------------------------------------------
    // Isolamento

    // Cenário: Dois tenants, mesmo painel.
    @Test
    void doisTenantsComOMesmoPainelNaoCruzamDados() {
        String painelA = montar(ROOT_A, VENDAS_POR_VENDEDOR);
        String painelB = montar(ROOT_B, VENDAS_POR_VENDEDOR);
        Scope gestorA = escopo("tenant-a", "gil", Map.of(), Roles.DASH_AUTHOR, "GESTOR");
        Scope gestorB = escopo("tenant-b", "gina", Map.of(), Roles.DASH_AUTHOR, "GESTOR");

        assertThat(consulta(gestorA, painelA, "vendas.por-vendedor", PERIODO).rows())
                .extracting(r -> r.get("vendedor")).containsExactly("Ana Prado", "Bruno Tavares");
        assertThat(consulta(gestorB, painelB, "vendas.por-vendedor", PERIODO).rows())
                .extracting(r -> r.get("vendedor")).containsExactly("Zeca do B");
        assertThatThrownBy(() -> consulta(gestorB, painelA, "vendas.por-vendedor", PERIODO))
                .as("painel do outro tenant").isInstanceOf(tech.integrall.archboard.core.erro.NotFoundException.class);
    }

    // Cenário: Vendedor vê só a própria carteira.
    @Test
    void vendedorVeSoAsProprasLinhas() {
        String painelA = montar(ROOT_A, VENDAS_POR_VENDEDOR);
        Scope vendedor1 = escopo("tenant-a", "ana", Map.of("vendedorId", "v1"), Roles.DASH_AUTHOR);
        Scope vendedor2 = escopo("tenant-a", "bruno", Map.of("vendedorId", "v2"), Roles.DASH_AUTHOR);

        DataResponse r1 = consulta(vendedor1, painelA, "vendas.por-vendedor", PERIODO);
        DataResponse r2 = consulta(vendedor2, painelA, "vendas.por-vendedor", PERIODO);

        assertThat(r1.rows()).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("vendedor", "Ana Prado");
            assertThat(new java.math.BigDecimal(r.get("total").toString())).isEqualByComparingTo("150");
        });
        assertThat(r1.meta().cached()).isFalse();
        assertThat(r2.rows()).extracting(r -> r.get("vendedor")).containsExactly("Bruno Tavares");
        assertThat(r2.meta().cached()).as("outro vendedor, outra chave de cache").isFalse();
    }

    // Cenário: Usuário sem o atributo de escopo.
    @Test
    void semAtributoESemBypassResponde403() {
        String painelA = montar(ROOT_A, VENDAS_POR_VENDEDOR);
        Scope semCarteira = escopo("tenant-a", "sem", Map.of(), Roles.DASH_AUTHOR);

        assertThatThrownBy(() -> consulta(semCarteira, painelA, "vendas.por-vendedor", PERIODO))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.SCOPE_ATTRIBUTE_MISSING));
    }

    @Test
    void filtroOpcionalNuloFuncionaNoPostgres() {
        String painelA = montar(ROOT_A, VENDAS_POR_VENDEDOR);
        Scope gestor = escopo("tenant-a", "gil", Map.of(), Roles.DASH_AUTHOR, "GESTOR");

        DataResponse soMga = consulta(gestor, painelA, "vendas.por-vendedor",
                "{\"periodo\": {\"inicio\": \"2026-11-01\", \"fim\": \"2026-11-30\"}, \"filial\": \"ldb\"}");

        assertThat(soMga.rows()).extracting(r -> r.get("vendedor")).containsExactly("Ana Prado");
    }

    // Cenário: Atributo de escopo do tipo lista (PostgreSQL: array) e lista vazia.
    @Test
    void carteiraComoArrayNoPostgresEListaVazia() {
        String dataset = """
                {"key": "pedidos.carteira", "name": "Pedidos da carteira", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required", "user": "by-attribute", "attribute": "carteira"},
                 "definition": {"sql": "select vendedor_id, count(*) as n from erp.pedido where tenant_id = :tenantId and vendedor_id = any(:scope.carteira) group by vendedor_id order by 1"}}
                """;
        String p = montar(ROOT_A, dataset);

        assertThat(consulta(escopo("tenant-a", "s", Map.of("carteira", List.of("v1", "v2")), Roles.DASH_AUTHOR), p,
                "pedidos.carteira", null).rows()).hasSize(2);
        assertThat(consulta(escopo("tenant-a", "s2", Map.of("carteira", List.of("v2")), Roles.DASH_AUTHOR), p,
                "pedidos.carteira", null).rows()).extracting(r -> r.get("vendedor_id")).containsExactly("v2");
        assertThat(consulta(escopo("tenant-a", "s3", Map.of("carteira", List.of()), Roles.DASH_AUTHOR), p,
                "pedidos.carteira", null).rows()).isEmpty();
    }

    @Test
    void listaExpandidaEmInNosOutrosBancosComTamanhoMaximo() {
        // O mesmo PostgreSQL, tratado como ANSI: prova a expansão em IN sem depender de outro banco.
        SqlDatasetExecutor ansi = new SqlDatasetExecutor((t, k) -> registro.find(t, k)
                .map(h -> new ConnectionHandle(h.dataSource(), SqlDialect.ANSI)), 3);
        DataService dadosAnsi = new DataService(paineis, new DashboardFormat(), catalogo, Map.of(DatasetType.SQL, ansi),
                permissoes, configuracao, new InMemoryCacheStore(relogio), auditoria, relogio);
        String p = montar(ROOT_A, """
                {"key": "pedidos.in", "name": "Pedidos por IN", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required", "user": "by-attribute", "attribute": "carteira"},
                 "definition": {"sql": "select count(*) as n from erp.pedido where tenant_id = :tenantId and vendedor_id in (:scope.carteira)"}}
                """);

        DataResponse r = dadosAnsi.query(escopo("tenant-a", "s", Map.of("carteira", List.of("v1", "v2")), Roles.DASH_AUTHOR),
                new DataRequest(null, p, "w7", "pedidos.in", null));
        assertThat(((Number) r.rows().get(0).get("n")).intValue()).isEqualTo(3);
        assertThatThrownBy(() -> dadosAnsi.query(escopo("tenant-a", "s", Map.of("carteira", List.of("a", "b", "c", "d")),
                Roles.DASH_AUTHOR), new DataRequest(null, p, "w7", "pedidos.in", null)))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.SCOPE_LIST_TOO_LARGE));
    }

    // Cenário: Variáveis de sessão só em PostgreSQL.
    @Test
    void transacaoRecebeTenantEUsuarioEElesNaoVazamParaAProximaConexao() {
        String p = montar(ROOT_A, """
                {"key": "sessao", "name": "Sessão", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required"}, "cache": {"ttlSeconds": 0},
                 "definition": {"sql": "select current_setting('app.tenant_id', true) as t, current_setting('app.user_id', true) as u, current_setting('transaction_read_only') as ro where :tenantId is not null"}}
                """);
        Scope ana = escopo("tenant-a", "ana", Map.of(), Roles.DASH_AUTHOR);

        assertThat(consulta(ana, p, "sessao", null).rows()).singleElement().satisfies(r -> {
            assertThat(r).containsEntry("t", "tenant-a").containsEntry("u", "ana").containsEntry("ro", "on");
        });
        try (Connection c = registro.find("tenant-a", "erp-leitura").orElseThrow().dataSource().getConnection();
             Statement s = c.createStatement(); var rs = s.executeQuery("select current_setting('app.tenant_id', true)")) {
            rs.next();
            assertThat(rs.getString(1)).as("SET LOCAL acaba com a transação").isNullOrEmpty();
        } catch (SQLException e) {
            throw new AssertionError(e);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Somente leitura

    // Cenário: Escrita barrada pela transação.
    @Test
    void escritaDentroDeWithFalhaNaTransacaoSomenteLeitura() throws SQLException {
        parametros.save("tenant-a", "data.require-readonly-user", "false", "admin", java.time.Instant.now());
        conectar(ROOT_A, "escritor");
        catalogo.save(ROOT_A, json("""
                {"key": "apagador", "name": "Tenta apagar", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required"},
                 "definition": {"sql": "with x as (delete from erp.pedido where tenant_id = :tenantId returning 1) select count(*) as n from x"}}
                """));
        String p = paineis.create(ROOT_A, painel("apagador")).id();

        assertThatThrownBy(() -> consulta(escopo("tenant-a", "u", Map.of(), Roles.DASH_AUTHOR), p, "apagador", null))
                .isInstanceOfSatisfying(DataQueryException.class, e -> {
                    assertThat(e.code()).isEqualTo(DataQueryException.FAILED);
                    assertThat(e.params()).containsEntry("sqlState", "25006");
                    assertThat(e.getMessage()).doesNotContain("delete");
                });
        try (Connection c = admin.getConnection(); var rs = c.createStatement().executeQuery("select count(*) from erp.pedido")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(4);
        }
    }

    // Cenário: Usuário com privilégio de escrita.
    @Test
    void conexaoComPrivilegioDeEscritaERecusadaCitandoOPrivilegio() {
        assertThatThrownBy(() -> conectar(ROOT_A, "escritor"))
                .isInstanceOfSatisfying(ConnectionException.class, e -> {
                    assertThat(e.code()).isEqualTo(ConnectionException.WRITE_PRIVILEGE);
                    assertThat(e.params().get("privilege").toString()).isIn("INSERT erp.pedido", "DELETE erp.pedido");
                });
        assertThatThrownBy(() -> cadastro.save(ROOT_A, json("{\"key\": \"dono\", \"jdbcUrl\": \"" + url()
                + "\", \"username\": \"" + ((PGSimpleDataSource) admin).getUser() + "\", \"password\": \""
                + ((PGSimpleDataSource) admin).getPassword() + "\"}")))
                .isInstanceOfSatisfying(ConnectionException.class,
                        e -> assertThat(e.params()).containsEntry("privilege", "SUPERUSER"));
        assertThat(conectar(ROOT_A, "leitor").dialect()).isEqualTo("POSTGRESQL");
    }

    // Cenário: Verificação desligada pelo tenant.
    @Test
    void verificacaoDesligadaAceitaMasAExecucaoContinuaSomenteLeitura() {
        parametros.save("tenant-a", "data.require-readonly-user", "false", "admin", java.time.Instant.now());

        assertThat(conectar(ROOT_A, "escritor").key()).isEqualTo("erp-leitura");
    }

    // ---------------------------------------------------------------------------------------------
    // Segredos

    // Cenários: Segredo não volta na API; Sem chave configurada.
    @Test
    void senhaSoCifradaNuncaNaApiESemChaveERecusada() throws SQLException {
        ConnectionView v = conectar(ROOT_A, "leitor");

        assertThat(v.hasSecret()).isTrue();
        // Nem a senha, nem campo de senha ou de segredo, nem texto cifrado ("secretName", o nome do cabeçalho
        // em HTTP e WebSocket, e "hasSecret" podem sair: não são o segredo).
        assertThat(MAPPER.writeValueAsString(cadastro.get(ROOT_A, "erp-leitura")))
                .doesNotContain("senha-leitor", "password", "\"secret\"", "ciphertext", "secretKeyId");
        try (Connection c = admin.getConnection(); var rs = c.createStatement().executeQuery(
                "select secret_key_id, secret_ciphertext from archboard.connection")) {
            rs.next();
            assertThat(rs.getString(1)).isEqualTo("k1");
            assertThat(rs.getString(2)).isNotBlank().doesNotContain("senha-leitor");
        }
        ConnectionService semChave = new ConnectionService(conexoes, new AesGcmSecretCipher(null),
                ConnectionProbe.driverManager(), permissoes, configuracao, auditoria, relogio, List.of());
        assertThatThrownBy(() -> semChave.save(ROOT_A, json("{\"key\": \"outra\", \"jdbcUrl\": \"" + url()
                + "\", \"username\": \"leitor\", \"password\": \"senha-leitor\"}")))
                .isInstanceOfSatisfying(SecretUnavailableException.class,
                        e -> assertThat(e.code()).isEqualTo(SecretUnavailableException.CIPHER_UNAVAILABLE));
        assertThat(auditoria.events().toString()).doesNotContain("senha-leitor").doesNotContain(rsSegredo());
    }

    private static String rsSegredo() throws SQLException {
        try (Connection c = admin.getConnection(); var rs = c.createStatement().executeQuery(
                "select secret_ciphertext from archboard.connection limit 1")) {
            return rs.next() ? rs.getString(1) : "nenhum";
        }
    }

    @Test
    void credencialNaUrlERecusada() {
        assertThatThrownBy(() -> cadastro.save(ROOT_A, json("{\"key\": \"x\", \"jdbcUrl\": \"" + url()
                + "&password=senha-leitor\", \"username\": \"leitor\"}")))
                .isInstanceOfSatisfying(ConnectionException.class,
                        e -> assertThat(e.code()).isEqualTo(ConnectionException.CREDENTIAL_IN_URL));
    }

    // ---------------------------------------------------------------------------------------------
    // Limites e recusa

    // Cenário: Limite de linhas.
    @Test
    void limiteDeLinhasTruncaEMarca() {
        String p = montar(ROOT_A, """
                {"key": "pedidos.todos", "name": "Pedidos", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required"}, "limits": {"maxRows": 2},
                 "definition": {"sql": "select * from erp.pedido where tenant_id = :tenantId order by valor"}}
                """);

        DataResponse r = consulta(escopo("tenant-a", "u", Map.of(), Roles.DASH_AUTHOR), p, "pedidos.todos", null);

        assertThat(r.rows()).hasSize(2);
        assertThat(r.meta().truncated()).isTrue();
    }

    // Cenário: Limite de tempo.
    @Test
    void limiteDeTempoCancelaAConsulta() {
        String p = montar(ROOT_A, """
                {"key": "lento", "name": "Lento", "type": "sql", "connection": "erp-leitura",
                 "scope": {"tenant": "required"}, "limits": {"timeoutSeconds": 1},
                 "definition": {"sql": "select pg_sleep(5) where :tenantId is not null"}}
                """);

        assertThatThrownBy(() -> consulta(escopo("tenant-a", "u", Map.of(), Roles.DASH_AUTHOR), p, "lento", null))
                .isInstanceOfSatisfying(DataQueryException.class,
                        e -> assertThat(e.code()).isEqualTo(DataQueryException.TIMEOUT));
    }

    // Cenário: Segunda instrução — recusada ao salvar, no banco real.
    @Test
    void segundaInstrucaoRecusadaAoSalvar() {
        conectar(ROOT_A, "leitor");

        assertThatThrownBy(() -> catalogo.save(ROOT_A, json(VENDAS_POR_VENDEDOR.replace("order by total desc",
                "order by total desc; delete from erp.pedido"))))
                .isInstanceOfSatisfying(InvalidDocumentException.class, e -> assertThat(e.violations())
                        .extracting(Violation::code).contains("dataset.sql.multiple-statements"));
    }

    @Test
    void conexaoDeOutroTenantNaoServe() {
        conectar(ROOT_A, "leitor");

        assertThatThrownBy(() -> catalogo.save(ROOT_B, json(VENDAS_POR_VENDEDOR)))
                .as("o tenant B não tem a conexão erp-leitura")
                .isInstanceOf(tech.integrall.archboard.core.dados.catalogo.DatasetCatalogException.class);
        assertThat(registro.find("tenant-b", "erp-leitura")).isEqualTo(Optional.empty());
    }
}
