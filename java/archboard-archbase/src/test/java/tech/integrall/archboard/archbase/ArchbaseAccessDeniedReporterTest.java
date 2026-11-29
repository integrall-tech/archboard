package tech.integrall.archboard.archbase;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.archbase.security.audit.ArchbaseSecurityEventLogger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Recusas do ArchBoard na trilha de segurança do Archbase. */
class ArchbaseAccessDeniedReporterTest {

    static final class TrilhaDeTeste extends ArchbaseSecurityEventLogger {
        final List<String> eventos = new ArrayList<>();

        TrilhaDeTeste() {
            super(null, null, null);
        }

        @Override
        public void acessoNegado(String usuario, String recurso, String acao, String portao) {
            eventos.add(usuario + "|" + recurso + "|" + acao + "|" + portao);
        }
    }

    @Test
    void levaUsuarioRecursoAcaoECaminho() {
        TrilhaDeTeste trilha = new TrilhaDeTeste();
        new ArchbaseAccessDeniedReporter(trilha, () -> Optional.of(Usuarios.autenticado(Usuarios.usuario("u", "t", "ana"))))
                .denied("/api/archboard/v1/dashboards/d1/releases", "PUBLISH", "DASHBOARD");

        assertThat(trilha.eventos).containsExactly(
                "ana|ARCHBOARD_DASHBOARD|PUBLISH|archboard /api/archboard/v1/dashboards/d1/releases");
    }
}
