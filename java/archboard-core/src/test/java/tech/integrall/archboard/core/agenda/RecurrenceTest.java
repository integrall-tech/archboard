package tech.integrall.archboard.core.agenda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** Tarefa 2.2: próxima ocorrência no fuso do tenant (spec scheduled-delivery, "Agenda por painel"). */
class RecurrenceTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");

    // Cenário: Hora no fuso do tenant.
    @Test
    void diariaAsSeteDeSaoPauloEDezUtc() {
        Recurrence r = new Recurrence(Frequency.DAILY, null, null, LocalTime.of(7, 0));
        assertThat(r.next(Instant.parse("2026-12-21T09:00:00Z"), SAO_PAULO)).isEqualTo(Instant.parse("2026-12-21T10:00:00Z"));
        // Às 07:00 em ponto já passou: vai para o dia seguinte.
        assertThat(r.next(Instant.parse("2026-12-21T10:00:00Z"), SAO_PAULO)).isEqualTo(Instant.parse("2026-12-22T10:00:00Z"));
    }

    // Cenário: Último dia do mês.
    @Test
    void mensalNoUltimoDia() {
        Recurrence r = new Recurrence(Frequency.MONTHLY, null, Recurrence.LAST_DAY, LocalTime.of(18, 0));
        Instant fevereiro = r.next(Instant.parse("2027-02-01T00:00:00Z"), SAO_PAULO);
        assertThat(fevereiro).isEqualTo(Instant.parse("2027-02-28T21:00:00Z"));
        assertThat(r.next(fevereiro, SAO_PAULO)).isEqualTo(Instant.parse("2027-03-31T21:00:00Z"));
    }

    @Test
    void mensalNoDiaQuinzeESemanalNaSegunda() {
        Recurrence mensal = new Recurrence(Frequency.MONTHLY, null, 15, LocalTime.of(8, 30));
        assertThat(mensal.next(Instant.parse("2026-12-20T00:00:00Z"), SAO_PAULO)).isEqualTo(Instant.parse("2027-01-15T11:30:00Z"));
        Recurrence semanal = new Recurrence(Frequency.WEEKLY, DayOfWeek.MONDAY, null, LocalTime.of(7, 0));
        // 21/12/2026 é segunda-feira; depois das 07:00 dela, a próxima é dia 28.
        assertThat(semanal.next(Instant.parse("2026-12-21T12:00:00Z"), SAO_PAULO)).isEqualTo(Instant.parse("2026-12-28T10:00:00Z"));
    }

    @Test
    void horarioDeVeraoSegueOJavaTime() {
        ZoneId novaYork = ZoneId.of("America/New_York");
        Recurrence r = new Recurrence(Frequency.DAILY, null, null, LocalTime.of(2, 30));
        // 14/03/2027: 02:30 não existe em Nova York; vai para 03:30 do horário de verão (07:30 UTC).
        assertThat(r.next(Instant.parse("2027-03-14T05:00:00Z"), novaYork)).isEqualTo(Instant.parse("2027-03-14T07:30:00Z"));
        // Antes do salto, 02:30 é 07:30 UTC; depois, 06:30 UTC.
        assertThat(r.next(Instant.parse("2027-03-14T08:00:00Z"), novaYork)).isEqualTo(Instant.parse("2027-03-15T06:30:00Z"));
    }

    @Test
    void diaDoMesForaDaFaixaERecusado() {
        assertThatThrownBy(() -> new Recurrence(Frequency.MONTHLY, null, 29, LocalTime.NOON))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Recurrence(Frequency.WEEKLY, null, null, LocalTime.NOON))
                .isInstanceOf(NullPointerException.class);
    }
}
