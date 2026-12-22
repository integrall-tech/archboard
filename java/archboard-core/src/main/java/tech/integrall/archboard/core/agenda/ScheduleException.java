package tech.integrall.archboard.core.agenda;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Erros das rotas de agenda (ADR-031, item 10; spec scheduled-delivery). */
public final class ScheduleException extends ArchBoardException {

    /** A instalação não tem o envio agendado: parâmetro desligado ou interface ausente. 501. */
    public static final String UNAVAILABLE = "schedule.unavailable";
    /** O tenant não ligou {@code schedule.enabled}. 403. */
    public static final String DISABLED = "schedule.disabled";
    /** Campo ausente ou inválido no pedido; {@code field} diz qual. 400. */
    public static final String REQUEST_INVALID = "schedule.request-invalid";
    /** Formato fora de {@code schedule.formats}. 400. */
    public static final String FORMAT_NOT_ALLOWED = "schedule.format.not-allowed";
    /** Grupo que o {@code RecipientDirectory} não oferece. 400. */
    public static final String GROUP_UNKNOWN = "schedule.group.unknown";
    /** Canal que o hospedeiro não fornece. 400. */
    public static final String CHANNEL_UNKNOWN = "schedule.channel.unknown";
    /** {@code schedule.open-url} vazio: a mensagem não teria o link para abrir o painel. 400. */
    public static final String OPEN_URL_MISSING = "schedule.open-url.missing";
    /** Acima de {@code schedule.max-per-tenant} agendas ativas. 409. */
    public static final String LIMIT = "schedule.limit";
    /** {@code schedule.timezone} do tenant não é um fuso válido. 400. */
    public static final String TIMEZONE_INVALID = "schedule.timezone.invalid";

    public ScheduleException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
