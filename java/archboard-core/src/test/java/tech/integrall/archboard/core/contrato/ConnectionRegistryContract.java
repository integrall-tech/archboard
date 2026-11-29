package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.execucao.ConnectionRegistry;

/** Suíte de contrato do {@link ConnectionRegistry}: conexão por tenant, utilizável, sem cruzar tenants. */
public abstract class ConnectionRegistryContract {

    protected static final String TENANT = "tenant-a";
    protected static final String OUTRO_TENANT = "tenant-b";
    protected static final String CHAVE = "erp-leitura";

    /** Registro em que {@link #TENANT} tem a conexão {@link #CHAVE} e {@link #OUTRO_TENANT} não tem nenhuma. */
    protected abstract ConnectionRegistry registryWithOneConnection();

    @Test
    void devolveUmaConexaoUtilizavelComDialeto() throws Exception {
        var handle = registryWithOneConnection().find(TENANT, CHAVE);

        assertThat(handle).isPresent();
        assertThat(handle.get().dialect()).isNotNull();
        try (Connection c = handle.get().dataSource().getConnection()) {
            assertThat(c.isValid(5)).isTrue();
        }
    }

    @Test
    void naoCruzaTenantsNemInventaChave() {
        ConnectionRegistry r = registryWithOneConnection();

        assertThat(r.find(OUTRO_TENANT, CHAVE)).isEmpty();
        assertThat(r.find(TENANT, "nao-existe")).isEmpty();
    }
}
