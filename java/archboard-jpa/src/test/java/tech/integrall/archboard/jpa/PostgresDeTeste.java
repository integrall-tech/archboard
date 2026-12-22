package tech.integrall.archboard.jpa;

import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Um PostgreSQL 15 em contêiner para todos os testes do módulo (RFC-001, seção 8: PostgreSQL 15 ou
 * superior). Sem Docker, os testes falham; não são pulados. Teste pulado não prova isolamento.
 */
final class PostgresDeTeste {

    static final String SCHEMA = "archboard";

    private static final PostgreSQLContainer CONTAINER = new PostgreSQLContainer("postgres:15-alpine");
    private static ArchBoardPersistence persistence;

    private PostgresDeTeste() {
    }

    static synchronized DataSource dataSource() {
        if (!CONTAINER.isRunning()) {
            CONTAINER.start();
        }
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setUrl(CONTAINER.getJdbcUrl());
        ds.setUser(CONTAINER.getUsername());
        ds.setPassword(CONTAINER.getPassword());
        return ds;
    }

    static synchronized ArchBoardPersistence persistence() {
        if (persistence == null) {
            persistence = new ArchBoardPersistence(dataSource(), SCHEMA);
        }
        return persistence;
    }

    /** Esvazia as tabelas do ArchBoard entre testes. */
    static void limpar() {
        persistence().runInTransaction(em -> em.createNativeQuery(
                "truncate table archboard.dashboard_schedule, archboard.dashboard_delivery, archboard.dashboard_template, archboard.asset, archboard.assistant_draft, archboard.assistant_message, archboard.assistant_session, archboard.connection, archboard.dataset, archboard.platform_dataset, archboard.tenant_setting, archboard.audit_event, archboard.release_target, archboard.dashboard_release,"
                        + " archboard.dashboard_version, archboard.dashboard cascade")
                .executeUpdate());
    }
}
