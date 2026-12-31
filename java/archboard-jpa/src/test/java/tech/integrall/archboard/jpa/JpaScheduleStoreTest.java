package tech.integrall.archboard.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.agenda.DeliveryRecord;
import tech.integrall.archboard.core.agenda.DeliveryStatus;
import tech.integrall.archboard.core.agenda.Frequency;
import tech.integrall.archboard.core.agenda.Recurrence;
import tech.integrall.archboard.core.agenda.Schedule;
import tech.integrall.archboard.core.agenda.ScheduleFormat;

/**
 * Tarefas 3.1 e 3.2 (ADR-031) no PostgreSQL: agendas por tenant, reserva da ocorrência com duas instâncias
 * concorrentes, histórico sem conteúdo, reserva da nova tentativa e limpeza.
 */
class JpaScheduleStoreTest {

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    private final JpaScheduleStore agendas = new JpaScheduleStore(PostgresDeTeste.persistence());
    private final JpaDeliveryStore historico = new JpaDeliveryStore(PostgresDeTeste.persistence());

    @BeforeEach
    void limpar() {
        PostgresDeTeste.limpar();
    }

    private static Schedule agenda(String tenant, String id, Recurrence r, boolean ativa, Instant proxima) {
        return new Schedule(id, tenant, "d1", r, ScheduleFormat.PDF, List.of("rev-a", "rev-b"), "email", ativa, proxima, "pia",
                T0.minusSeconds(3600), T0.minusSeconds(3600));
    }

    private static DeliveryRecord linha(String tenant, String id, Instant fim, Instant retryAt) {
        return new DeliveryRecord(id, tenant, "s1", T0, fim.minusSeconds(5), fim, "r1", 3, "rev-a", 2, 1,
                retryAt == null ? DeliveryStatus.SENT : DeliveryStatus.FAILED, retryAt == null ? null : "render.timeout",
                "f".repeat(64), retryAt, retryAt == null ? null : "widget.needs-config");
    }

    @Test
    void gravaLeEFiltraPorTenant() {
        Recurrence semanal = new Recurrence(Frequency.WEEKLY, DayOfWeek.MONDAY, null, LocalTime.of(7, 30));
        Recurrence ultimoDia = new Recurrence(Frequency.MONTHLY, null, Recurrence.LAST_DAY, LocalTime.of(18, 0));
        Schedule s1 = agendas.save(agenda("t1", "s1", semanal, true, T0));
        agendas.save(agenda("t1", "s2", ultimoDia, false, null));
        agendas.save(agenda("t2", "s3", semanal, true, T0));

        assertThat(agendas.find("t1", "s1")).contains(s1);
        assertThat(agendas.find("t2", "s1")).isEmpty();
        assertThat(agendas.find("t1", "s2").orElseThrow().recurrence()).isEqualTo(ultimoDia);
        assertThat(agendas.list("t1", "d1")).extracting(Schedule::id).containsExactly("s1", "s2");
        assertThat(agendas.countActive("t1")).isEqualTo(1);

        agendas.save(new Schedule("s1", "t1", "d1", semanal, ScheduleFormat.PNG, List.of("rev-b"), "email", true, T0, "pia",
                s1.createdAt(), T0));
        assertThat(agendas.find("t1", "s1").orElseThrow().groups()).containsExactly("rev-b");

        assertThat(agendas.delete("t2", "s1")).isFalse();
        assertThat(agendas.delete("t1", "s1")).isTrue();
        assertThat(agendas.find("t1", "s1")).isEmpty();
    }

    @Test
    void vencidasSoAsAtivasDeTodosOsTenants() {
        Recurrence diaria = new Recurrence(Frequency.DAILY, null, null, LocalTime.of(7, 0));
        agendas.save(agenda("t1", "s1", diaria, true, T0));
        agendas.save(agenda("t2", "s2", diaria, true, T0.minusSeconds(60)));
        agendas.save(agenda("t1", "s3", diaria, true, T0.plusSeconds(60)));
        agendas.save(agenda("t1", "s4", diaria, false, null));
        assertThat(agendas.due(T0, 10)).extracting(Schedule::id).containsExactly("s2", "s1");
        assertThat(agendas.due(T0, 1)).extracting(Schedule::id).containsExactly("s2");
    }

    // Cenário: Duas instâncias.
    @Test
    void duasInstanciasConcorrentesSoUmaReservaAOcorrencia() throws Exception {
        Recurrence diaria = new Recurrence(Frequency.DAILY, null, null, LocalTime.of(7, 0));
        for (int rodada = 0; rodada < 10; rodada++) {
            PostgresDeTeste.limpar();
            agendas.save(agenda("t1", "s1", diaria, true, T0));
            Schedule lida = agendas.due(T0, 10).get(0);
            CountDownLatch largada = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                List<Future<Boolean>> reservas = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    reservas.add(pool.submit(() -> {
                        largada.await();
                        return agendas.advance("t1", "s1", lida.nextRunAt(), T0.plusSeconds(86_400));
                    }));
                }
                largada.countDown();
                int passaram = 0;
                for (Future<Boolean> r : reservas) {
                    passaram += r.get() ? 1 : 0;
                }
                assertThat(passaram).as("rodada %d", rodada).isEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
        }
        assertThat(agendas.find("t1", "s1").orElseThrow().nextRunAt()).isEqualTo(T0.plusSeconds(86_400));
        // Pausada não é reservada.
        agendas.save(agenda("t1", "s1", diaria, false, T0));
        assertThat(agendas.advance("t1", "s1", T0, T0.plusSeconds(86_400))).isFalse();
    }

    @Test
    void historicoNovaTentativaReservadaUmaVezELimpeza() throws Exception {
        historico.append(linha("t1", "h1", T0, null));
        historico.append(linha("t1", "h2", T0.plusSeconds(10), T0.plusSeconds(600)));
        historico.append(linha("t2", "h3", T0.plusSeconds(20), null));

        assertThat(historico.list("t1", "s1", 10)).extracting(DeliveryRecord::id).containsExactly("h2", "h1");
        DeliveryRecord falha = historico.list("t1", "s1", 10).get(0);
        assertThat(falha.errorCode()).isEqualTo("render.timeout");
        assertThat(falha.releaseNumber()).isEqualTo(3);
        assertThat(falha.renderKey()).hasSize(64);
        // Código de detalhe (migração V11): gravado na falha, vazio no envio que deu certo.
        assertThat(falha.detailCode()).isEqualTo("widget.needs-config");
        assertThat(historico.list("t1", "s1", 10).get(1).detailCode()).isNull();

        assertThat(historico.dueRetries(T0, 10)).isEmpty();
        assertThat(historico.dueRetries(T0.plusSeconds(600), 10)).extracting(DeliveryRecord::id).containsExactly("h2");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch largada = new CountDownLatch(1);
            List<Future<Boolean>> r = List.of(1, 2).stream().map(i -> pool.submit(() -> {
                largada.await();
                return historico.claimRetry("t1", "h2");
            })).toList();
            largada.countDown();
            assertThat(r.get(0).get() ^ r.get(1).get()).isTrue();
        } finally {
            pool.shutdownNow();
        }
        assertThat(historico.dueRetries(T0.plusSeconds(600), 10)).isEmpty();

        // Cenário 3.2: limpeza por schedule.history-days.
        assertThat(historico.purge(T0.plusSeconds(15))).isEqualTo(2);
        assertThat(historico.list("t1", "s1", 10)).isEmpty();
        assertThat(historico.list("t2", "s1", 10)).extracting(DeliveryRecord::id).containsExactly("h3");
    }
}
