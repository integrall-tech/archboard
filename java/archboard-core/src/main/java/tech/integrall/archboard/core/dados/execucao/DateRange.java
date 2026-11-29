package tech.integrall.archboard.core.dados.execucao;

import java.time.LocalDate;

/** Valor de parâmetro {@code dateRange}: {@code :nome.inicio} e {@code :nome.fim}. */
public record DateRange(LocalDate inicio, LocalDate fim) {
}
