package tech.integrall.archboard.jpa;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceConfiguration;
import jakarta.persistence.PersistenceUnitTransactionType;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.hibernate.jpa.HibernatePersistenceProvider;
import tech.integrall.archboard.jpa.entidade.AssetEntity;
import tech.integrall.archboard.jpa.entidade.DashboardTemplateEntity;
import tech.integrall.archboard.jpa.entidade.AssistantDraftEntity;
import tech.integrall.archboard.jpa.entidade.AssistantMessageEntity;
import tech.integrall.archboard.jpa.entidade.AssistantSessionEntity;
import tech.integrall.archboard.jpa.entidade.AuditEventEntity;
import tech.integrall.archboard.jpa.entidade.ConnectionEntity;
import tech.integrall.archboard.jpa.entidade.DisplayLinkEntity;
import tech.integrall.archboard.jpa.entidade.DeliveryEntity;
import tech.integrall.archboard.jpa.entidade.ScheduleEntity;
import tech.integrall.archboard.jpa.entidade.DatasetEntity;
import tech.integrall.archboard.jpa.entidade.PlatformDatasetEntity;
import tech.integrall.archboard.jpa.entidade.DashboardEntity;
import tech.integrall.archboard.jpa.entidade.DashboardReleaseEntity;
import tech.integrall.archboard.jpa.entidade.DashboardVersionEntity;
import tech.integrall.archboard.jpa.entidade.ReleaseTargetEntity;
import tech.integrall.archboard.jpa.entidade.TenantSettingEntity;

/**
 * Persistência própria do ArchBoard sobre o {@link DataSource} do hospedeiro (RFC-001, seção 8).
 *
 * <p>Migra o schema do ArchBoard com Flyway, numa tabela de histórico separada da do hospedeiro, e cria
 * uma {@link EntityManagerFactory} privada, com as entidades do ArchBoard. A fábrica não é exposta como
 * bean: um segundo {@code EntityManagerFactory} no contexto faria a autoconfiguração JPA do Spring Boot
 * recuar e o hospedeiro perderia a dele. As transações são locais ao ArchBoard.
 */
public final class ArchBoardPersistence implements AutoCloseable {

    /** Tabela de histórico do Flyway do ArchBoard, dentro do schema do ArchBoard. */
    public static final String MIGRATION_HISTORY_TABLE = "archboard_schema_history";

    private static final String MIGRATIONS = "classpath:tech/integrall/archboard/jpa/migracao";
    private static final Pattern SCHEMA_NAME = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private final EntityManagerFactory emf;

    /**
     * Migra o schema e prepara a fábrica.
     *
     * @param dataSource conexão do hospedeiro
     * @param schema     schema do ArchBoard, parâmetro {@code archboard.schema} (RFC-005)
     */
    public ArchBoardPersistence(DataSource dataSource, String schema) {
        Objects.requireNonNull(dataSource, "dataSource");
        if (schema == null || !SCHEMA_NAME.matcher(schema).matches()) {
            throw new IllegalArgumentException("schema inválido: " + schema);
        }
        migrate(dataSource, schema);
        this.emf = createFactory(dataSource, schema);
    }

    private static void migrate(DataSource dataSource, String schema) {
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .createSchemas(true)
                .table(MIGRATION_HISTORY_TABLE)
                .locations(MIGRATIONS)
                .load()
                .migrate();
    }

    private static EntityManagerFactory createFactory(DataSource dataSource, String schema) {
        PersistenceConfiguration config = new PersistenceConfiguration("archboard")
                .provider(HibernatePersistenceProvider.class.getName())
                .transactionType(PersistenceUnitTransactionType.RESOURCE_LOCAL)
                .managedClass(DashboardEntity.class)
                .managedClass(DashboardVersionEntity.class)
                .managedClass(DashboardReleaseEntity.class)
                .managedClass(ReleaseTargetEntity.class)
                .managedClass(AuditEventEntity.class)
                .managedClass(TenantSettingEntity.class)
                .managedClass(DatasetEntity.class)
                .managedClass(PlatformDatasetEntity.class)
                .managedClass(ConnectionEntity.class)
                .managedClass(DisplayLinkEntity.class)
                .managedClass(AssistantSessionEntity.class)
                .managedClass(AssistantMessageEntity.class)
                .managedClass(AssistantDraftEntity.class)
                .managedClass(AssetEntity.class)
                .managedClass(DashboardTemplateEntity.class)
                .managedClass(ScheduleEntity.class)
                .managedClass(DeliveryEntity.class)
                .property("jakarta.persistence.nonJtaDataSource", dataSource)
                .property("hibernate.default_schema", schema)
                // O schema é das migrações; a fábrica só confere que as entidades batem com ele.
                .property("jakarta.persistence.schema-generation.database.action", "none")
                .property("hibernate.hbm2ddl.auto", "validate");
        return config.createEntityManagerFactory();
    }

    /** Executa numa transação e devolve o resultado; em erro, desfaz. */
    public <T> T inTransaction(Function<EntityManager, T> work) {
        return emf.callInTransaction(work);
    }

    public void runInTransaction(Consumer<EntityManager> work) {
        emf.runInTransaction(work);
    }

    @Override
    public void close() {
        emf.close();
    }
}
