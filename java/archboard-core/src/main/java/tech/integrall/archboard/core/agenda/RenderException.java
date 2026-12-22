package tech.integrall.archboard.core.agenda;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/**
 * Falha de desenho. O código vai para o histórico do envio (ADR-031, item 9).
 */
public class RenderException extends ArchBoardException {

    /** O desenho passou de {@code render.timeout}. */
    public static final String TIMEOUT = "render.timeout";
    /** Um widget da página de desenho terminou com erro: o painel incompleto não é enviado (ADR-031, item 5). */
    public static final String WIDGET_FAILED = "render.widget-failed";
    /** O navegador não abriu ou a página não respondeu. */
    public static final String FAILED = "render.failed";

    public RenderException(String code, Map<String, Object> params) {
        super(code, params);
    }

    public RenderException(String code, Map<String, Object> params, Throwable cause) {
        super(code, params);
        initCause(cause);
    }
}
