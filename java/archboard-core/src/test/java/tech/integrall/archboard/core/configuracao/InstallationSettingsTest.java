package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Nível de instalação e {@code tenant-defaults} (RFC-005, seções 2 e 3.1). */
class InstallationSettingsTest {

    @Test
    void semConfiguracaoValeOCatalogo() {
        InstallationSettings i = InstallationSettings.defaults();

        assertThat(i.get(SettingsCatalog.SCHEMA)).isEqualTo("archboard");
        assertThat(i.get(SettingsCatalog.DATA_MAX_ROWS_CEILING)).isEqualTo(50000);
        assertThat(i.get(SettingsCatalog.DATA_TIMEOUT_CEILING)).isEqualTo(Duration.ofSeconds(60));
        assertThat(i.get(SettingsCatalog.LOCALES)).containsExactly("pt-BR", "en-US", "es");
        assertThat(i.get(SettingsCatalog.SECRETS_MASTER_KEY)).isNull();
    }

    @Test
    void leTextoListaDuracaoETamanho() {
        InstallationSettings i = InstallationSettings.from(Map.of(
                "schema", "paineis",
                "locales", List.of("pt-BR", "es"),
                "default-locale", "es",
                "data.timeout-ceiling", "2m",
                "packages.max-size", "10MB"));

        assertThat(i.get(SettingsCatalog.SCHEMA)).isEqualTo("paineis");
        assertThat(i.get(SettingsCatalog.LOCALES)).containsExactly("pt-BR", "es");
        assertThat(i.get(SettingsCatalog.DATA_TIMEOUT_CEILING)).isEqualTo(Duration.ofMinutes(2));
        assertThat(i.get(SettingsCatalog.PACKAGES_MAX_SIZE)).isEqualTo(new ByteSize(10L * 1024 * 1024));
    }

    @Test
    void chaveDesconhecidaImpedeASubida() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("dados.maximo", "10")))
                .isInstanceOfSatisfying(SettingException.class, e -> {
                    assertThat(e.code()).isEqualTo(SettingException.UNKNOWN_KEY);
                    assertThat(e.params()).containsEntry("key", "dados.maximo");
                });
    }

    @Test
    void chaveDeTenantNaoEDeInstalacao() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("data.max-rows", "10")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(SettingException.NOT_TENANT_LEVEL));
    }

    @Test
    void valorInvalidoImpedeASubida() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("data.max-rows-ceiling", "muitas")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(SettingException.INVALID_VALUE));
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("stream.transport", "pombo")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(SettingException.NOT_ALLOWED));
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("schema", "archboard; drop")))
                .isInstanceOf(SettingException.class);
    }

    @Test
    void idiomaPadraoPrecisaEstarEntreOsIdiomas() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("locales", "pt-BR", "default-locale", "en-US")))
                .isInstanceOf(SettingException.class);
    }

    @Test
    void padraoDaInstalacaoParaChaveDeTenant() {
        InstallationSettings i = InstallationSettings.from(Map.of("tenant-defaults.data.max-rows", "2000"));

        assertThat(i.tenantDefault(SettingsCatalog.DATA_MAX_ROWS)).contains(2000);
    }

    @Test
    void padraoDaInstalacaoAcimaDoTetoImpedeASubida() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of(
                "data.max-rows-ceiling", "1000", "tenant-defaults.data.max-rows", "2000")))
                .isInstanceOfSatisfying(SettingException.class, e -> {
                    assertThat(e.code()).isEqualTo(SettingException.ABOVE_CEILING);
                    assertThat(e.params()).containsEntry("ceiling", 1000);
                });
    }

    @Test
    void padraoDeTenantComChaveDesconhecidaImpedeASubida() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("tenant-defaults.dados.maximo", "1")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.params()).containsEntry("key", "tenant-defaults.dados.maximo"));
    }

    @Test
    void pisoEDuracaoNoPadraoDeTenant() {
        assertThatThrownBy(() -> InstallationSettings.from(Map.of("tenant-defaults.data.min-refresh", "5s")))
                .isInstanceOfSatisfying(SettingException.class,
                        e -> assertThat(e.code()).isEqualTo(SettingException.BELOW_FLOOR));
    }
}
