package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.destino.TargetDirectory;
import tech.integrall.archboard.core.painel.destino.TargetKind;
import tech.integrall.archboard.core.painel.destino.TargetOption;

/**
 * Suíte de contrato do {@link TargetDirectory} (ADR-023). O hospedeiro estende esta classe com o próprio
 * diretório, que precisa ter ao menos duas opções de cada tipo para o tenant de {@link #scope()}.
 */
public abstract class TargetDirectoryContract {

    /** Diretório com ao menos duas opções de cada tipo para o tenant do escopo. */
    protected abstract TargetDirectory directory();

    /** Escopo de um publicador do tenant que o diretório conhece. */
    protected Scope scope() {
        return new Scope("tenant-a", "publicador", Set.of("DASH_PUBLISHER"), Map.of());
    }

    @Test
    void buscaVaziaListaOpcoesDeCadaTipo() {
        for (TargetKind kind : TargetKind.values()) {
            assertThat(directory().search(scope(), kind, "", 10)).as(kind.name()).isNotNull().hasSizeGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void respeitaOLimite() {
        for (TargetKind kind : TargetKind.values()) {
            assertThat(directory().search(scope(), kind, "", 1)).as(kind.name()).hasSizeLessThanOrEqualTo(1);
        }
    }

    @Test
    void opcoesTemValorERotulo() {
        for (TargetKind kind : TargetKind.values()) {
            for (TargetOption o : directory().search(scope(), kind, "", 10)) {
                assertThat(o.value()).isNotBlank();
                assertThat(o.label()).isNotBlank();
            }
        }
    }

    @Test
    void buscaSemResultadoDevolveListaVazia() {
        assertThat(directory().search(scope(), TargetKind.ROLE, "zzz-nenhuma-opcao-zzz", 10)).isNotNull().isEmpty();
    }
}
