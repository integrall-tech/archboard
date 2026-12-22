package tech.integrall.archboard.core.agenda;

import java.util.List;

/**
 * Pedido de criação ou alteração de uma agenda, como vem da API.
 *
 * @param frequency  {@code daily}, {@code weekly} ou {@code monthly}
 * @param dayOfWeek  na semanal: {@code monday} a {@code sunday}
 * @param dayOfMonth na mensal: 1 a 28, ou 0 para o último dia
 * @param time       hora e minuto, {@code HH:mm}
 * @param format     {@code png} ou {@code pdf}
 * @param groups     identificadores dos grupos
 * @param channel    chave do canal
 */
public record ScheduleInput(String frequency, String dayOfWeek, Integer dayOfMonth, String time, String format,
                            List<String> groups, String channel) {
}
