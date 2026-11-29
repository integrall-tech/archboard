package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.execucao.DatasetProvider;
import tech.integrall.archboard.core.dados.execucao.DatasetQuery;
import tech.integrall.archboard.core.dados.execucao.DatasetResult;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Suíte de contrato do {@link DatasetProvider} (RFC-001, seção 3): chave e contrato válidos, saída com os
 * campos declarados e resultado que depende do tenant do escopo, nunca de parâmetro.
 */
public abstract class DatasetProviderContract {

    protected abstract DatasetProvider provider();

    /** Dois escopos de tenants diferentes que têm dados diferentes no provider. */
    protected abstract Scope tenantA();

    protected abstract Scope tenantB();

    protected Map<String, Object> params() {
        return Map.of();
    }

    private DatasetResult run(Scope s) {
        return provider().execute(new DatasetQuery(provider().key(), params(), 100, Duration.ofSeconds(5), "p", "w"), s);
    }

    @Test
    void chaveEContratoValidos() {
        DatasetProvider p = provider();

        assertThat(p.key()).matches("[a-z0-9][a-z0-9_.-]{0,99}");
        assertThat(p.contract().name()).isNotBlank();
        assertThat(p.contract().scope()).isNotNull();
    }

    @Test
    void saidaTemOsCamposDeclarados() {
        DatasetResult r = run(tenantA());

        assertThat(r.fields()).extracting(FieldInfo::field)
                .containsExactlyElementsOf(provider().contract().output().stream().map(OutputField::field).toList());
        r.rows().forEach(row -> assertThat(row.keySet()).isSubsetOf(r.fields().stream().map(FieldInfo::field).toList()));
    }

    @Test
    void resultadoDependeDoTenantDoEscopo() {
        assertThat(run(tenantA()).rows()).isNotEqualTo(run(tenantB()).rows());
    }
}
