package tech.integrall.archboard.core.contrato;

import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsProvider;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.dados.InMemoryConnectionStore;
import tech.integrall.archboard.core.dados.InMemoryDatasetStore;
import tech.integrall.archboard.core.dados.cache.CacheStore;
import tech.integrall.archboard.core.dados.cache.InMemoryCacheStore;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.PermissionEvaluator;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tech.integrall.archboard.core.seguranca.SecretCipher;

/** As suítes de contrato contra as implementações padrão do núcleo e as de memória dos testes (tarefa 7.1). */
class ContratosNoNucleoTest {

    @Nested
    class Auditoria extends AuditSinkContract {
        private RecordingAuditSink sink;

        @Override
        protected AuditSink emptySink() {
            sink = new RecordingAuditSink();
            return sink;
        }

        @Override
        protected List<AuditEvent> recorded(String tenantId) {
            return sink.events().stream().filter(e -> e.tenantId().equals(tenantId)).toList();
        }
    }

    @Nested
    class ParametrosEmMemoria extends TenantSettingStoreContract {
        @Override
        protected TenantSettingStore emptyStore() {
            return new InMemoryTenantSettingStore();
        }
    }

    @Nested
    class ProviderPadrao extends SettingsProviderContract {
        @Override
        protected SettingsProvider emptyProvider() {
            return new DefaultSettingsProvider(new InMemoryTenantSettingStore(), InstallationSettings.defaults(),
                    Clock.systemUTC());
        }
    }

    @Nested
    class CachePadrao extends CacheStoreContract {
        @Override
        protected CacheStore emptyCache(Clock clock) {
            return new InMemoryCacheStore(clock);
        }
    }

    @Nested
    class CifraPadrao extends SecretCipherContract {
        @Override
        protected SecretCipher configuredCipher() {
            return new AesGcmSecretCipher("k1:" + Base64.getEncoder().encodeToString(new byte[32]));
        }
    }

    @Nested
    class DatasetsEmMemoria extends DatasetStoreContract {
        @Override
        protected DatasetStore emptyStore() {
            return new InMemoryDatasetStore();
        }
    }

    @Nested
    class ConexoesEmMemoria extends ConnectionStoreContract {
        @Override
        protected ConnectionStore emptyStore() {
            return new InMemoryConnectionStore();
        }
    }

    @Nested
    class PermissoesPadrao extends PermissionEvaluatorContract {
        @Override
        protected PermissionEvaluator evaluator() {
            return new RolePermissionEvaluator();
        }

        @Override
        protected Scope tenantAdmin() {
            return new Scope("t1", "ana", Set.of(Roles.DASH_ADMIN), Map.of());
        }
    }

    /** Diretório de memória, como exemplo do contrato para o hospedeiro. */
    @Nested
    class DiretorioDeDestinos extends TargetDirectoryContract {
        @Override
        protected tech.integrall.archboard.core.painel.destino.TargetDirectory directory() {
            var opcoes = java.util.Map.of(
                    tech.integrall.archboard.core.painel.destino.TargetKind.ROLE, List.of(op("supervisor", "Supervisor"), op("gestor", "Gestor comercial")),
                    tech.integrall.archboard.core.painel.destino.TargetKind.USER, List.of(op("u1", "Ana Prado"), op("u2", "Bruno Tavares")),
                    tech.integrall.archboard.core.painel.destino.TargetKind.SLOT, List.of(op("home.vendedor", "Início do vendedor"), op("home.supervisor", "Início do supervisor")));
            return (scope, kind, query, limit) -> opcoes.get(kind).stream()
                    .filter(o -> o.value().contains(query) || o.label().toLowerCase().contains(query.toLowerCase()))
                    .limit(limit).toList();
        }

        private static tech.integrall.archboard.core.painel.destino.TargetOption op(String v, String l) {
            return new tech.integrall.archboard.core.painel.destino.TargetOption(v, l);
        }
    }
}
