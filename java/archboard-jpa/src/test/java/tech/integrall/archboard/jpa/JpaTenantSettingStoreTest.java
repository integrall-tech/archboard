package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.json.JsonMapper;

/** Tarefa 5.2 no PostgreSQL: parâmetros por tenant na tabela, sem cruzar tenants. */
class JpaTenantSettingStoreTest {

    private final JpaTenantSettingStore store = new JpaTenantSettingStore(PostgresDeTeste.persistence());

    @BeforeEach
    void limpar() {
        PostgresDeTeste.limpar();
    }

    @Test
    void gravaRegravaELePorTenant() {
        store.save("t1", "data.max-rows", "100", "ana", Instant.now());
        store.save("t1", "data.max-rows", "200", "ana", Instant.now());
        store.save("t1", "datasets.allowed-types", "[\"sql\",\"static\"]", "ana", Instant.now());
        store.save("t2", "data.max-rows", "9", "bia", Instant.now());

        assertThat(store.load("t1")).containsOnly(Map.entry("data.max-rows", "200"),
                Map.entry("datasets.allowed-types", "[\"sql\", \"static\"]"));
        assertThat(store.load("t2")).containsOnly(Map.entry("data.max-rows", "9"));
        assertThat(store.load("t3")).isEmpty();
    }

    @Test
    void cicloCompletoPeloNucleo() {
        InstallationSettings i = InstallationSettings.defaults();
        Clock relogio = Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), ZoneOffset.UTC);
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(store, i, relogio), i,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        Scope admin = new Scope("t1", "ana", Set.of(Roles.DASH_ADMIN), Map.of());

        cfg.set(admin, "data.timeout", JsonMapper.builder().build().readTree("\"10s\""));

        assertThat(cfg.get("t1", SettingsCatalog.DATA_TIMEOUT)).hasSeconds(10);
        assertThat(cfg.get("t2", SettingsCatalog.DATA_TIMEOUT)).hasSeconds(15);
    }
}
