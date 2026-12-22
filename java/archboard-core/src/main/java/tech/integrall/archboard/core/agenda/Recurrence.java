package tech.integrall.archboard.core.agenda;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Quando uma agenda envia (ADR-031, item 1): frequência, dia e hora no fuso do tenant.
 *
 * <p>A hora local é convertida pelo {@code java.time}: num salto do horário de verão, uma hora que não existe vai para
 * a primeira hora válida depois dela, e uma hora repetida usa a primeira das duas.
 *
 * @param frequency  diária, semanal ou mensal
 * @param dayOfWeek  dia da semana, só na semanal
 * @param dayOfMonth dia do mês de 1 a 28, ou {@link #LAST_DAY} para o último, só na mensal
 * @param time       hora e minuto
 */
public record Recurrence(Frequency frequency, DayOfWeek dayOfWeek, Integer dayOfMonth, LocalTime time) {

    /** Último dia do mês. */
    public static final int LAST_DAY = 0;

    public Recurrence {
        Objects.requireNonNull(frequency, "frequency");
        Objects.requireNonNull(time, "time");
        time = time.withSecond(0).withNano(0);
        switch (frequency) {
            case DAILY -> {
                dayOfWeek = null;
                dayOfMonth = null;
            }
            case WEEKLY -> {
                Objects.requireNonNull(dayOfWeek, "dayOfWeek");
                dayOfMonth = null;
            }
            case MONTHLY -> {
                Objects.requireNonNull(dayOfMonth, "dayOfMonth");
                if (dayOfMonth < LAST_DAY || dayOfMonth > 28) {
                    throw new IllegalArgumentException("dayOfMonth must be 1..28 or 0 (last day)");
                }
                dayOfWeek = null;
            }
        }
    }

    /** A primeira ocorrência estritamente depois de {@code after}, no fuso {@code zone}. */
    public Instant next(Instant after, ZoneId zone) {
        LocalDate day = after.atZone(zone).toLocalDate();
        // Começa no dia de "after" e avança; no pior caso (mensal) bastam dois meses.
        for (int i = 0; i < 70; i++) {
            LocalDate candidate = day.plusDays(i);
            if (matches(candidate)) {
                Instant at = ZonedDateTime.of(candidate, time, zone).toInstant();
                if (at.isAfter(after)) {
                    return at;
                }
            }
        }
        throw new IllegalStateException("no occurrence found");
    }

    private boolean matches(LocalDate date) {
        return switch (frequency) {
            case DAILY -> true;
            case WEEKLY -> date.getDayOfWeek() == dayOfWeek;
            case MONTHLY -> dayOfMonth == LAST_DAY
                    ? date.getDayOfMonth() == YearMonth.from(date).lengthOfMonth()
                    : date.getDayOfMonth() == dayOfMonth;
        };
    }
}
