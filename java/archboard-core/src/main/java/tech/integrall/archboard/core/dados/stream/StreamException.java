package tech.integrall.archboard.core.dados.stream;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Canal de tempo real recusado (ADR-011, adendo; ADR-025). */
public class StreamException extends ArchBoardException {

    /** O tenant já tem {@code stream.max-subscriptions} datasets {@code stream} com espectadores. 429. */
    public static final String LIMIT_SUBSCRIPTIONS = "stream.limit.subscriptions";
    /** A instalação não tem o conector do protocolo da conexão (MQTT sem {@code archboard-mqtt}). */
    public static final String PROTOCOL_UNAVAILABLE = "dataset.stream.protocol-unavailable";
    /** Dataset que não é {@code stream} pedido no canal, ou {@code stream} pedido em {@code /data}. */
    public static final String WRONG_TYPE = "dataset.stream.wrong-type";

    public StreamException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
