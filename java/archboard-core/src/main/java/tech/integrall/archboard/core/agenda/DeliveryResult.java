package tech.integrall.archboard.core.agenda;

/**
 * Resultado de uma entrega.
 *
 * @param delivered quantos destinatários o canal aceitou
 * @param errorCode código da falha, ou {@code null} quando todos foram aceitos
 */
public record DeliveryResult(int delivered, String errorCode) {

    public static DeliveryResult sent(int delivered) {
        return new DeliveryResult(delivered, null);
    }

    public static DeliveryResult failed(String errorCode) {
        return new DeliveryResult(0, errorCode == null ? "schedule.channel.failed" : errorCode);
    }

    public boolean ok() {
        return errorCode == null;
    }
}
