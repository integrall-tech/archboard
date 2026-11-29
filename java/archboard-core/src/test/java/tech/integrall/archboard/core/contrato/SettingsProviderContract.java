package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.configuracao.SettingLevel;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.SettingsProvider;
import tech.integrall.archboard.core.escopo.Scope;

/** Suíte de contrato do {@link SettingsProvider} (RFC-005, seção 5). */
public abstract class SettingsProviderContract {

    /** Provider sem nenhum valor gravado, sobre a instalação padrão. */
    protected abstract SettingsProvider emptyProvider();

    private static final Scope ADMIN = new Scope("t1", "ana", Set.of("DASH_ADMIN"), Map.of());

    @Test
    void semValorDevolveOPadrao() {
        SettingsProvider p = emptyProvider();

        assertThat(p.get("t1", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(5000);
        assertThat(p.get("t1", SettingsCatalog.DATASETS_AUTHORING)).isEqualTo("platform");
    }

    @Test
    void gravadoValeNaLeituraSeguinte() {
        SettingsProvider p = emptyProvider();
        p.set("t1", SettingsCatalog.DATA_TIMEOUT, Duration.ofSeconds(10), ADMIN);

        assertThat(p.get("t1", SettingsCatalog.DATA_TIMEOUT)).isEqualTo(Duration.ofSeconds(10));
    }

    @Test
    void tenantsSeparados() {
        SettingsProvider p = emptyProvider();
        p.set("t1", SettingsCatalog.DATA_MAX_ROWS, 100, ADMIN);

        assertThat(p.get("t2", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(5000);
    }

    @Test
    void todosSaoChavesDeTenant() {
        Map<String, Object> all = emptyProvider().all("t1");

        assertThat(all).isNotEmpty();
        assertThat(all.keySet()).allSatisfy(k -> assertThat(SettingsCatalog.find(k))
                .hasValueSatisfying(key -> assertThat(key.level()).isEqualTo(SettingLevel.TENANT)));
    }
}
