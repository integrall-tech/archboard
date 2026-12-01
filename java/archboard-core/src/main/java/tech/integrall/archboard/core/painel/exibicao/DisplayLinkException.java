package tech.integrall.archboard.core.painel.exibicao;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Erros do link de exibição (ADR-024). Os de token respondem 401; os de criação, 400. */
public final class DisplayLinkException extends ArchBoardException {

    /** Token ausente, mal formado ou desconhecido. */
    public static final String INVALID = "display.link.invalid";
    /** Link revogado: a tela mostra o aviso de acesso encerrado. */
    public static final String REVOKED = "display.link.revoked";
    /** Validade terminada: a tela mostra o aviso de acesso encerrado. */
    public static final String EXPIRED = "display.link.expired";
    /** Validade fora de 1 a {@code display.token-max-days}. */
    public static final String VALIDITY = "display.link.validity";
    /** Nome ou atributos de escopo inválidos. */
    public static final String REQUEST_INVALID = "display.link.request-invalid";
    /** Instalação sem armazenamento de links de exibição. */
    public static final String UNAVAILABLE = "display.link.unavailable";
    /** Chamada de dados para outra publicação que não a do link. */
    public static final String OTHER_RELEASE = "display.link.other-release";

    public DisplayLinkException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
