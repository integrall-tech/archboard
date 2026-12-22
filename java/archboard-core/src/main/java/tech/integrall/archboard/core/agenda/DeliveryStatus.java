package tech.integrall.archboard.core.agenda;

/** Resultado de uma tentativa de envio de um desenho (ADR-031, item 9). */
public enum DeliveryStatus {
    /** O canal aceitou todos os destinatários. */
    SENT("sent"),
    /** O canal aceitou parte dos destinatários; não há nova tentativa, para ninguém receber duas vezes. */
    PARTIAL("partial"),
    /** Falha de desenho ou de entrega. */
    FAILED("failed"),
    /** Ocorrência que não enviou nada, com o motivo no código. */
    SKIPPED("skipped");

    private final String value;

    DeliveryStatus(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static DeliveryStatus of(String value) {
        for (DeliveryStatus s : values()) {
            if (s.value.equals(value)) {
                return s;
            }
        }
        throw new IllegalArgumentException(value);
    }
}
