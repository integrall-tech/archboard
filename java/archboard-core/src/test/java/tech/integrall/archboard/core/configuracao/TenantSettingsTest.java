package tech.integrall.archboard.core.configuracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Spec configuration, pelo núcleo. */
class TenantSettingsTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final MutableClock relogio = new MutableClock(Instant.parse("2026-11-29T12:00:00Z"));
    private final InMemoryTenantSettingStore armazenamento = new InMemoryTenantSettingStore();
    private final RecordingAuditSink auditoria = new RecordingAuditSink();
    private final List<SettingChange> eventos = new ArrayList<>();

    private final Scope adminA = new Scope("tenant-a", "ana", Set.of(Roles.DASH_ADMIN), Map.of());
    private final Scope adminB = new Scope("tenant-b", "bia", Set.of(Roles.DASH_ADMIN), Map.of());
    private final Scope autorA = new Scope("tenant-a", "abel", Set.of(Roles.DASH_AUTHOR), Map.of());

    private TenantSettings configuracao(InstallationSettings instalacao) {
        return new TenantSettings(new DefaultSettingsProvider(armazenamento, instalacao, relogio), instalacao,
                new RolePermissionEvaluator(), auditoria, relogio, List.of(eventos::add));
    }

    private final TenantSettings padrao = configuracao(InstallationSettings.defaults());

    private static JsonNode json(String texto) {
        return MAPPER.readTree(texto);
    }

    // Cenário: Chave desconhecida.
    @Test
    void chaveDesconhecidaERecusadaEInformada() {
        assertThatThrownBy(() -> padrao.set(adminA, "dados.maximo", json("10")))
                .isInstanceOfSatisfying(SettingException.class, e -> {
                    assertThat(e.code()).isEqualTo(SettingException.UNKNOWN_KEY);
                    assertThat(e.params()).containsEntry("key", "dados.maximo");
                });
        assertThatThrownBy(() -> padrao.get("tenant-a", "dados.maximo")).isInstanceOf(SettingException.class);
    }

    // Cenário: Tenant sem valor definido.
    @Test
    void tenantSemValorUsaOPadraoDoCatalogo() {
        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(5000);
    }

    // Cenário: Padrão trocado pela instalação.
    @Test
    void tenantSemValorUsaOPadraoDaInstalacao() {
        TenantSettings cfg = configuracao(InstallationSettings.from(Map.of("tenant-defaults.data.max-rows", "2000")));

        assertThat(cfg.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(2000);
    }

    // Cenário: Valor acima do teto.
    @Test
    void valorAcimaDoTetoERecusadoCitandoOTeto() {
        assertThatThrownBy(() -> padrao.set(adminA, "data.max-rows", json("50001")))
                .isInstanceOfSatisfying(SettingException.class, e -> {
                    assertThat(e.code()).isEqualTo(SettingException.ABOVE_CEILING);
                    assertThat(e.params()).containsEntry("key", "data.max-rows")
                            .containsEntry("ceiling", 50000)
                            .containsEntry("ceilingKey", "data.max-rows-ceiling");
                });
        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(5000);
    }

    @Test
    void padraoDoCatalogoAcimaDeUmTetoMenorFicaNoTeto() {
        TenantSettings cfg = configuracao(InstallationSettings.from(Map.of("data.max-rows-ceiling", "1000")));

        assertThat(cfg.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(1000);
    }

    @Test
    void valorForaDaFaixaOuDoTipoERecusado() {
        assertThatThrownBy(() -> padrao.set(adminA, "data.max-rows", json("0")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.BELOW_MINIMUM));
        assertThatThrownBy(() -> padrao.set(adminA, "data.max-rows", json("\"5000\"")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.INVALID_VALUE));
        assertThatThrownBy(() -> padrao.set(adminA, "datasets.allowed-types", json("[\"sql\", \"ftp\"]")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.NOT_ALLOWED));
        assertThatThrownBy(() -> padrao.set(adminA, "data.min-refresh", json("\"5s\"")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.BELOW_FLOOR));
    }

    @Test
    void chaveDeInstalacaoNaoSeGravaPeloTenant() {
        assertThatThrownBy(() -> padrao.set(adminA, "data.max-rows-ceiling", json("999999")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.NOT_TENANT_LEVEL));
        assertThatThrownBy(() -> padrao.set(adminA, "secrets.master-key", json("\"chave\"")))
                .isInstanceOfSatisfying(SettingException.class, e -> assertThat(e.code()).isEqualTo(SettingException.NOT_TENANT_LEVEL));
    }

    @Test
    void soAdministradorDoTenantGrava() {
        assertThatThrownBy(() -> padrao.set(autorA, "data.max-rows", json("100")))
                .isInstanceOf(PermissionDeniedException.class);
    }

    // Cenário: Limite alterado — sem reinício e com auditoria.
    @Test
    void alteracaoValeNaHoraEEAuditadaComAnteriorNovoEAutor() {
        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_TIMEOUT)).isEqualTo(Duration.ofSeconds(15));

        padrao.set(adminA, "data.timeout", json("\"10s\""));

        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_TIMEOUT)).isEqualTo(Duration.ofSeconds(10));
        assertThat(auditoria.events()).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo(AuditEventTypes.SETTING_CHANGED);
            assertThat(e.userId()).isEqualTo("ana");
            assertThat(e.details()).containsEntry("key", "data.timeout")
                    .containsEntry("previous", "15s").containsEntry("current", "10s");
        });
        assertThat(eventos).singleElement().satisfies(ev -> assertThat(ev.current()).isEqualTo(Duration.ofSeconds(10)));
    }

    @Test
    void alteracaoDeUmTenantNaoAtingeOutro() {
        padrao.set(adminA, "data.max-rows", json("100"));

        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(100);
        assertThat(padrao.get("tenant-b", SettingsCatalog.DATA_MAX_ROWS)).isEqualTo(5000);
        assertThat(padrao.describe(adminB)).filteredOn(v -> v.key().equals("data.max-rows"))
                .singleElement().satisfies(v -> assertThat(v.origin()).isEqualTo(SettingOrigin.CATALOG));
    }

    @Test
    void cacheCurtoExpiraPeloTtlDaInstalacao() {
        padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS);
        armazenamento.saveBehindTheCache("tenant-a", "data.max-rows", "100");

        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).as("dentro do TTL").isEqualTo(5000);
        relogio.advance(Duration.ofSeconds(31));
        assertThat(padrao.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).as("depois do TTL").isEqualTo(100);
    }

    // Cenário: Provider do hospedeiro.
    @Test
    void providerDoHospedeiroEUsadoEAindaFicaDentroDoTeto() {
        SettingsProvider doHospedeiro = new SettingsProvider() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T get(String tenantId, SettingKey<T> key) {
                return key.equals(SettingsCatalog.DATA_MAX_ROWS) ? (T) Integer.valueOf(900000) : key.defaultValue();
            }

            @Override
            public Map<String, Object> all(String tenantId) {
                return Map.of();
            }

            @Override
            public void set(String tenantId, SettingKey<?> key, Object value, Scope actor) {
            }

            @Override
            public Optional<Object> stored(String tenantId, SettingKey<?> key) {
                return Optional.empty();
            }
        };
        TenantSettings cfg = new TenantSettings(doHospedeiro, InstallationSettings.defaults(),
                new RolePermissionEvaluator(), auditoria, relogio, List.of());

        assertThat(cfg.get("tenant-a", SettingsCatalog.DATA_MAX_ROWS)).as("teto 50000").isEqualTo(50000);
        assertThat(cfg.get("tenant-a", SettingsCatalog.DATA_TIMEOUT)).isEqualTo(Duration.ofSeconds(15));
    }

    @Test
    void telaGeradaDoCatalogoComOrigemLimiteESemSegredos() {
        TenantSettings cfg = configuracao(InstallationSettings.from(Map.of("tenant-defaults.data.timeout", "20s")));
        cfg.set(adminA, "data.max-rows", json("100"));

        List<SettingView> tela = cfg.describe(adminA);

        assertThat(tela).extracting(SettingView::key).doesNotContain("secrets.master-key", "schema", "data.max-rows-ceiling");
        assertThat(tela).filteredOn(v -> v.key().equals("data.max-rows")).singleElement().satisfies(v -> {
            assertThat(v.value()).isEqualTo(100);
            assertThat(v.origin()).isEqualTo(SettingOrigin.TENANT);
            assertThat(v.limit()).isEqualTo(50000);
            assertThat(v.limitKind()).isEqualTo(Limit.Kind.CEILING);
            assertThat(v.group()).isEqualTo("dados");
        });
        assertThat(tela).filteredOn(v -> v.key().equals("data.timeout")).singleElement().satisfies(v -> {
            assertThat(v.value()).isEqualTo("20s");
            assertThat(v.origin()).isEqualTo(SettingOrigin.INSTALLATION);
        });
        assertThatThrownBy(() -> cfg.describe(autorA)).isInstanceOf(PermissionDeniedException.class);
    }

    /** Relógio que o teste avança. */
    static final class MutableClock extends Clock {
        private Instant agora;

        MutableClock(Instant inicio) {
            this.agora = inicio;
        }

        void advance(Duration d) {
            agora = agora.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
