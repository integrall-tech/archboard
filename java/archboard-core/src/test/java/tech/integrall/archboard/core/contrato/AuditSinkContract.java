package tech.integrall.archboard.core.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEvent;
import tech.integrall.archboard.core.auditoria.AuditSink;

/** Suíte de contrato do {@link AuditSink} (constituição, qualidade 1). */
public abstract class AuditSinkContract {

    /** Destino vazio. */
    protected abstract AuditSink emptySink();

    /** Eventos gravados para o tenant, na ordem em que entraram. */
    protected abstract List<AuditEvent> recorded(String tenantId);

    private static final Instant T = Instant.parse("2026-11-29T12:00:00Z").truncatedTo(ChronoUnit.MILLIS);

    @Test
    void gravaOEventoComDetalhes() {
        AuditSink sink = emptySink();
        sink.record(new AuditEvent("data.query", "t1", "ana", T, "dataset", "vendas.total",
                Map.of("rows", 3, "result", "ok")));

        assertThat(recorded("t1")).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo("data.query");
            assertThat(e.userId()).isEqualTo("ana");
            assertThat(e.resourceId()).isEqualTo("vendas.total");
            assertThat(e.details()).containsEntry("result", "ok");
            assertThat(((Number) e.details().get("rows")).intValue()).isEqualTo(3);
        });
    }

    @Test
    void eventosDeUmTenantNaoAparecemNoOutro() {
        AuditSink sink = emptySink();
        sink.record(new AuditEvent("x", "t1", "u", T, null, null, Map.of()));
        sink.record(new AuditEvent("y", "t2", "u", T, null, null, Map.of()));

        assertThat(recorded("t1")).extracting(AuditEvent::type).containsExactly("x");
        assertThat(recorded("t2")).extracting(AuditEvent::type).containsExactly("y");
    }

    @Test
    void aceitaDetalhesVaziosERecursoNulo() {
        AuditSink sink = emptySink();
        sink.record(new AuditEvent("setting.changed", "t1", "u", T, null, null, Map.of()));

        assertThat(recorded("t1")).hasSize(1);
    }
}
