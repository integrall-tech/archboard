package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tarefa 5.1: o catálogo tem as chaves da RFC-005, cada uma com tipo, padrão, faixa e nível. */
class SettingsCatalogTest {

    @Test
    void temTodasAsChavesDaRfc005() {
        assertThat(SettingsCatalog.all()).extracting(SettingKey::key).contains(
                "schema", "api-path", "locales", "default-locale", "stream.transport", "stream.grace-period",
                "data.max-rows-ceiling", "data.timeout-ceiling", "data.min-refresh-floor", "cache.store",
                "assets.store", "assets.max-size", "packages.max-size", "packages.max-entries", "packages.max-uncompressed-size",
                "packages.max-compression-ratio", "server.jwt.issuers", "server.jwt.audience", "server.oidc.issuer", "server.oidc.client-id", "embed.token-ttl", "embed.allowed-origins", "security.block-private-hosts",
                "assistant.available", "audit.retention-days", "settings.provider", "settings.cache-ttl",
                "secrets.cipher", "secrets.master-key", "data.pool.max-size", "data.pool.idle-timeout",
                "data.max-list-size", "http.max-response-size",
                "datasets.authoring", "datasets.allowed-types", "data.max-rows", "data.timeout", "data.min-refresh",
                "data.default-cache-ttl", "data.require-readonly-user", "http.allowed-hosts",
                "stream.max-subscriptions", "stream.max-messages-per-second",
                "layout.modes-enabled", "layout.grid.columns", "layout.grid.row-height", "layout.grid.gap",
                "layout.grid.breakpoints", "layout.canvas.presets", "layout.canvas.snap", "editor.undo-steps",
                "editor.autosave", "widgets.enabled-types", "widgets.iframe-allowed-origins",
                "theme.default-scheme", "theme.palettes", "maps.geojson",
                "blueprint.enabled", "blueprint.max-steps", "blueprint.max-expression-depth", "blueprint.max-expression-ops", "blueprint.max-list-size",
                "blueprint.navigate-routes", "assistant.enabled", "assistant.provider", "assistant.model",
                "assistant.max-tokens-per-message", "assistant.max-tool-calls", "assistant.send-data-samples",
                "publish.self-publish", "publish.slots", "display.token-max-days", "export.image.enabled",
                "templates.product-enabled", "packages.import-enabled", "packages.export-enabled",
                "mobile.unsupported-widget", "mobile.offline-cache",
                "schedule.available", "schedule.poll-interval", "schedule.history-days", "render.chromium-path",
                "render.page-url", "render.timeout", "render.max-concurrent", "schedule.enabled", "schedule.timezone",
                "schedule.formats", "schedule.open-url", "schedule.max-per-tenant", "schedule.max-recipients",
                "schedule.max-attempts", "schedule.retry-interval", "render.viewport-width");
    }

    @Test
    void padraoDeCadaChaveEstaNaPropriaFaixa() {
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.defaultValue() != null) {
                SettingValues.check(key, key.defaultValue());
                Object relido = SettingValues.fromJson(key, SettingValues.toJson(key, key.defaultValue()));
                assertThat(relido).as(key.key()).isEqualTo(key.defaultValue());
            }
        }
    }

    @Test
    void padroesDeTenantRespeitamOsLimitesPadraoDaInstalacao() {
        InstallationSettings i = InstallationSettings.defaults();
        for (SettingKey<?> key : SettingsCatalog.all()) {
            if (key.limit() != null) {
                i.checkLimit(key, key.defaultValue());
            }
        }
    }

    @Test
    void osTresParesDeLimite() {
        assertThat(SettingsCatalog.DATA_MAX_ROWS.limit()).isEqualTo(new Limit("data.max-rows-ceiling", Limit.Kind.CEILING));
        assertThat(SettingsCatalog.DATA_TIMEOUT.limit()).isEqualTo(new Limit("data.timeout-ceiling", Limit.Kind.CEILING));
        assertThat(SettingsCatalog.DATA_MIN_REFRESH.limit()).isEqualTo(new Limit("data.min-refresh-floor", Limit.Kind.FLOOR));
        assertThat(SettingsCatalog.all()).filteredOn(k -> k.limit() != null).hasSize(3);
    }

    @Test
    void soAChaveMestraEAChaveDoProvedorSaoSegredo() {
        // A chave do provedor de modelo (ADR-026, item 4) e a que assina a incorporação (ADR-027, item 5) também.
        assertThat(SettingsCatalog.all()).filteredOn(SettingKey::secret).extracting(SettingKey::key)
                .containsExactlyInAnyOrder("secrets.master-key", "assistant.api-key", "embed.signing-key");
        assertThat(Set.of(SettingLevel.values())).hasSize(2);
    }
}
