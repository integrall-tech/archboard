package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tools.jackson.databind.json.JsonMapper;

/** Suíte de contrato do {@link TenantSettingStore}. */
public abstract class TenantSettingStoreContract {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    protected abstract TenantSettingStore emptyStore();

    @Test
    void gravaELeOValorJson() {
        TenantSettingStore s = emptyStore();
        s.save("t1", "data.max-rows", "100", "ana", Instant.now());
        s.save("t1", "datasets.allowed-types", "[\"sql\",\"static\"]", "ana", Instant.now());

        assertThat(MAPPER.readTree(s.load("t1").get("data.max-rows")).intValue()).isEqualTo(100);
        assertThat(MAPPER.readTree(s.load("t1").get("datasets.allowed-types"))).isEqualTo(MAPPER.readTree("[\"sql\",\"static\"]"));
    }

    @Test
    void regravarSubstitui() {
        TenantSettingStore s = emptyStore();
        s.save("t1", "data.max-rows", "100", "ana", Instant.now());
        s.save("t1", "data.max-rows", "200", "ana", Instant.now());

        assertThat(s.load("t1")).hasSize(1);
        assertThat(MAPPER.readTree(s.load("t1").get("data.max-rows")).intValue()).isEqualTo(200);
    }

    @Test
    void tenantsSeparados() {
        TenantSettingStore s = emptyStore();
        s.save("t1", "data.max-rows", "100", "ana", Instant.now());

        assertThat(s.load("t2")).isEmpty();
    }
}
