package tech.integrall.archboard.core.dados.saida;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Chamada de saída recusada pela política (ADR-025, item 4). 400 na gravação; erro do widget na execução. */
public class OutboundException extends ArchBoardException {

    /** Host fora de {@code http.allowed-hosts} do tenant. */
    public static final String HOST_NOT_ALLOWED = "outbound.host-not-allowed";
    /** Host que resolve para endereço privado, local ou de metadados, com o bloqueio ligado. */
    public static final String PRIVATE_ADDRESS = "outbound.private-address";
    /** Host que não resolve. */
    public static final String UNRESOLVED = "outbound.unresolved";
    /** URL sem host, com credencial ou com esquema que o tipo de conexão não aceita. */
    public static final String INVALID_URL = "outbound.invalid-url";

    public OutboundException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
