package tech.integrall.archboard.core.agenda;

import java.util.List;

/**
 * O que o formulário da agenda oferece no tenant (rota {@code /schedules/options}).
 *
 * @param groups   grupos do {@link RecipientDirectory}
 * @param channels canais do hospedeiro
 * @param formats  formatos de {@code schedule.formats}
 * @param timezone fuso de {@code schedule.timezone}, para o formulário mostrar
 */
public record ScheduleOptions(List<RecipientGroup> groups, List<Channel> channels, List<String> formats, String timezone) {

    /** Canal de entrega, com a chave gravada na agenda e o nome mostrado. */
    public record Channel(String key, String name) {
    }
}
