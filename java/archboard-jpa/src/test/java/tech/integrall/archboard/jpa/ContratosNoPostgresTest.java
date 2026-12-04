package tech.integrall.archboard.jpa;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.postgresql.ds.PGSimpleDataSource;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.SettingsProvider;
import tech.integrall.archboard.core.configuracao.TenantSettingStore;
import tech.integrall.archboard.core.contrato.AuditSinkContract;
import tech.integrall.archboard.core.contrato.ConnectionRegistryContract;
import tech.integrall.archboard.core.contrato.ConnectionStoreContract;
import tech.integrall.archboard.core.contrato.DatasetStoreContract;
import tech.integrall.archboard.core.contrato.SettingsProviderContract;
import tech.integrall.archboard.core.contrato.TenantSettingStoreContract;
import tech.integrall.archboard.core.dados.catalogo.DatasetStore;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;
import tech.integrall.archboard.core.seguranca.AesGcmSecretCipher;
import tools.jackson.databind.json.JsonMapper;

/** As suítes de contrato do núcleo contra as implementações padrão em PostgreSQL (tarefa 7.1). */
class ContratosNoPostgresTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Nested
    class Auditoria extends AuditSinkContract {
        @Override
        protected AuditSink emptySink() {
            PostgresDeTeste.limpar();
            return new JpaAuditSink(PostgresDeTeste.persistence());
        }

        @Override
        @SuppressWarnings("unchecked")
        protected List<AuditEvent> recorded(String tenantId) {
            List<AuditEvent> events = new ArrayList<>();
            try (Connection c = PostgresDeTeste.dataSource().getConnection(); Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("select type, user_id, occurred_at, resource_type, resource_id, details::text"
                         + " from archboard.audit_event where tenant_id = '" + tenantId + "' order by occurred_at, id")) {
                while (rs.next()) {
                    events.add(new AuditEvent(rs.getString(1), tenantId, rs.getString(2), rs.getTimestamp(3).toInstant(),
                            rs.getString(4), rs.getString(5), MAPPER.readValue(rs.getString(6), Map.class)));
                }
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException(e);
            }
            return events;
        }
    }

    @Nested
    class Arquivos extends tech.integrall.archboard.core.contrato.AssetStoreContract {
        @Override
        protected tech.integrall.archboard.core.arquivos.AssetStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaAssetStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class ImportacaoDePacotes extends tech.integrall.archboard.core.contrato.PackageImportStoreContract {
        @Override
        protected Stores emptyStores() {
            PostgresDeTeste.limpar();
            ArchBoardPersistence p = PostgresDeTeste.persistence();
            return new Stores(new JpaPackageImportStore(p), new JpaDashboardStore(p), new JpaDatasetStore(p), new JpaAssetStore(p));
        }
    }

    @Nested
    class Templates extends tech.integrall.archboard.core.contrato.TemplateStoreContract {
        @Override
        protected tech.integrall.archboard.core.templates.TemplateStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaTemplateStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class SessoesDoAssistente extends tech.integrall.archboard.core.contrato.AssistantSessionStoreContract {
        @Override
        protected tech.integrall.archboard.core.assistente.AssistantSessionStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaAssistantSessionStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class Parametros extends TenantSettingStoreContract {
        @Override
        protected TenantSettingStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaTenantSettingStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class ProviderSobreTabela extends SettingsProviderContract {
        @Override
        protected SettingsProvider emptyProvider() {
            PostgresDeTeste.limpar();
            return new DefaultSettingsProvider(new JpaTenantSettingStore(PostgresDeTeste.persistence()),
                    InstallationSettings.defaults(), Clock.systemUTC());
        }
    }

    @Nested
    class Datasets extends DatasetStoreContract {
        @Override
        protected DatasetStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaDatasetStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class Conexoes extends ConnectionStoreContract {
        @Override
        protected ConnectionStore emptyStore() {
            PostgresDeTeste.limpar();
            return new JpaConnectionStore(PostgresDeTeste.persistence());
        }
    }

    @Nested
    class RegistroComPool extends ConnectionRegistryContract {
        @Override
        protected ConnectionRegistry registryWithOneConnection() {
            PostgresDeTeste.limpar();
            PGSimpleDataSource ds = (PGSimpleDataSource) PostgresDeTeste.dataSource();
            AesGcmSecretCipher cipher = new AesGcmSecretCipher("k1:" + Base64.getEncoder().encodeToString(new byte[32]));
            JpaConnectionStore store = new JpaConnectionStore(PostgresDeTeste.persistence());
            store.save(TENANT, new StoredConnection(CHAVE, tech.integrall.archboard.core.dados.conexao.ConnectionKind.JDBC, ds.getUrl(), ds.getUser(), null,
                    cipher.encrypt(TENANT, ds.getPassword()),
                    Instant.now(), "u"));
            return new PooledConnectionRegistry(store, cipher, 2, Duration.ofMinutes(1));
        }
    }
}
