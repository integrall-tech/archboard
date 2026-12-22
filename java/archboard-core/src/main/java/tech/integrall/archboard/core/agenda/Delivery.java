package tech.integrall.archboard.core.agenda;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Um envio para o canal do hospedeiro: um desenho e as pessoas que o recebem (ADR-031, item 7). O ArchBoard não
 * guarda endereço nem credencial; o canal resolve o endereço pelo identificador do usuário.
 *
 * @param tenantId    tenant
 * @param scheduleId  agenda
 * @param occurrence  ocorrência prevista
 * @param attempt     tentativa, a partir de 1
 * @param recipients  identificadores dos usuários que recebem este desenho
 * @param locales     idioma de cada destinatário (BCP 47), quando conhecido; o canal usa o padrão da instalação nos
 *                    demais
 * @param title       título do painel
 * @param link        endereço para abrir o painel, montado com {@code schedule.open-url}
 * @param file        o arquivo
 * @param fileName    nome sugerido do arquivo
 * @param messageKey  chave do texto padrão da mensagem nos resource bundles do ArchBoard
 */
public record Delivery(String tenantId, String scheduleId, Instant occurrence, int attempt, List<String> recipients,
                       Map<String, String> locales, String title, String link, RenderedFile file, String fileName,
                       String messageKey) {

    public Delivery {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(scheduleId, "scheduleId");
        Objects.requireNonNull(occurrence, "occurrence");
        recipients = List.copyOf(recipients);
        locales = locales == null ? Map.of() : Map.copyOf(locales);
        Objects.requireNonNull(file, "file");
    }

    /** Sem destinatários nem conteúdo, para log. */
    @Override
    public String toString() {
        return "Delivery[tenantId=" + tenantId + ", scheduleId=" + scheduleId + ", occurrence=" + occurrence + ", attempt="
                + attempt + ", recipients=" + recipients.size() + ", file=" + file + "]";
    }
}
