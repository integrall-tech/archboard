package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;

/** Schema próprio, migrações e barreiras do banco (RFC-001, seção 8; tarefa 3.2). */
class EsquemaDoArchBoardTest {

    private final DataSource ds = PostgresDeTeste.dataSource();
    private final ArchBoardPersistence persistence = PostgresDeTeste.persistence();

    @BeforeEach
    void limpar() {
        PostgresDeTeste.limpar();
    }

    @Test
    void tudoFicaNoSchemaDoArchBoardComHistoricoProprio() throws SQLException {
        assertThat(consulta("select table_name from information_schema.tables where table_schema = 'archboard' order by 1"))
                .containsExactly("archboard_schema_history", "asset", "assistant_draft", "assistant_message", "assistant_session", "audit_event", "connection", "dashboard", "dashboard_delivery", "dashboard_release", "dashboard_schedule", "dashboard_template",
                        "dashboard_version", "dataset", "display_link", "platform_dataset", "release_target", "tenant_setting");
        assertThat(consulta("select table_name from information_schema.tables where table_schema = 'public'"))
                .as("nada no schema do hospedeiro").isEmpty();
    }

    @Test
    void todaTabelaDeTenantTemTenantIdNaoNuloNoInicioDaChave() throws SQLException {
        List<String> tabelas = consulta("select table_name from information_schema.tables"
                + " where table_schema = 'archboard' and table_name not in ('archboard_schema_history', 'platform_dataset')");
        for (String tabela : tabelas) {
            assertThat(consulta("select is_nullable from information_schema.columns where table_schema = 'archboard'"
                    + " and table_name = '" + tabela + "' and column_name = 'tenant_id'"))
                    .as(tabela).containsExactly("NO");
            assertThat(consulta("select a.attname from pg_index i"
                    + " join pg_class c on c.oid = i.indrelid join pg_namespace n on n.oid = c.relnamespace"
                    + " join pg_attribute a on a.attrelid = c.oid and a.attnum = i.indkey[0]"
                    + " where i.indisprimary and n.nspname = 'archboard' and c.relname = '" + tabela + "'"))
                    .as("primeira coluna da chave de %s", tabela).containsExactly("tenant_id");
        }
    }

    @Test
    void migracaoDeNovoNaoFazNada() {
        new ArchBoardPersistence(ds, PostgresDeTeste.SCHEMA).close();
    }

    @Test
    void schemaConfiguravel() throws SQLException {
        try (ArchBoardPersistence outro = new ArchBoardPersistence(ds, "paineis_de_teste")) {
            new JpaDashboardStore(outro).insert("t1", rascunho());
        }
        assertThat(consulta("select count(*) from paineis_de_teste.dashboard")).containsExactly("1");
        assertThat(consulta("select count(*) from archboard.dashboard")).containsExactly("0");
    }

    @Test
    void schemaComNomeInvalidoERecusado() {
        assertThatThrownBy(() -> new ArchBoardPersistence(ds, "archboard; drop table x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void publicacaoNaoPodeSerAlteradaNemPorSql() throws SQLException {
        JpaDashboardStore store = new JpaDashboardStore(persistence);
        DashboardDraft d = store.insert("t1", rascunho());
        DashboardRelease r = store.addRelease("t1", new DashboardRelease(null, d.id(), 0, d.documentJson(),
                List.of("vendas.total"), List.of(), Instant.now(), "u1"));

        assertThatThrownBy(() -> executa("update archboard.dashboard_release set document = '{}' where id = '" + r.id() + "'"))
                .isInstanceOf(SQLException.class).hasMessageContaining("imutável");
    }

    @Test
    void chaveEstrangeiraNaoAceitaPainelDeOutroTenant() throws SQLException {
        JpaDashboardStore store = new JpaDashboardStore(persistence);
        DashboardDraft d = store.insert("tenant-a", rascunho());

        assertThatThrownBy(() -> executa("insert into archboard.dashboard_version"
                + " (tenant_id, id, dashboard_id, number, document, created_at, created_by)"
                + " values ('tenant-b', 'v1', '" + d.id() + "', 1, '{}', now(), 'u1')"))
                .isInstanceOf(SQLException.class).hasMessageContaining("fk_dashboard_version_dashboard");
    }

    @Test
    void auditoriaGravaOsDetalhesEmJsonb() throws SQLException {
        new JpaAuditSink(persistence).record(new AuditEvent("dashboard.created", "t1", "u1", Instant.now(),
                "dashboard", "d1", Map.of("versao", 3)));

        assertThat(consulta("select details ->> 'versao' from archboard.audit_event where tenant_id = 't1'"))
                .containsExactly("3");
    }

    private static DashboardDraft rascunho() {
        String id = java.util.UUID.randomUUID().toString();
        Instant t = Instant.now();
        return new DashboardDraft(id, "Vendas", "{\"schemaVersion\":1}", t, "u1", t, "u1", null);
    }

    private List<String> consulta(String sql) throws SQLException {
        try (Connection c = ds.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            List<String> linhas = new ArrayList<>();
            while (rs.next()) {
                linhas.add(rs.getString(1));
            }
            return linhas;
        }
    }

    private void executa(String sql) throws SQLException {
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    @Test
    void datasetDaPlataformaNaoTemTenant() throws SQLException {
        assertThat(consulta("select column_name from information_schema.columns where table_schema = 'archboard'"
                + " and table_name = 'platform_dataset' and column_name = 'tenant_id'")).isEmpty();
    }
}
