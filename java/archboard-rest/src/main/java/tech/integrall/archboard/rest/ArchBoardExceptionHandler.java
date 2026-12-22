package tech.integrall.archboard.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tech.integrall.archboard.core.configuracao.SettingException;
import tech.integrall.archboard.core.erro.ArchBoardException;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.erro.UnauthenticatedException;
import tech.integrall.archboard.core.mensagem.Messages;
import tech.integrall.archboard.core.erro.InvalidDocumentException;
import tech.integrall.archboard.core.painel.Violation;

/**
 * Erros da API em {@code application/problem+json} (RFC 9457; RFC-001, seção 5): {@code code} estável,
 * os valores citados como membros de extensão e o texto no idioma de {@code Accept-Language}. Vale só
 * para os controladores {@link ArchBoardApi}.
 */
@RestControllerAdvice(annotations = ArchBoardApi.class)
public class ArchBoardExceptionHandler {

    static final String REQUEST_INVALID = "request.invalid";
    private static final String INTERNAL = "internal.error";
    private static final System.Logger LOG = System.getLogger(ArchBoardExceptionHandler.class.getName());

    private final Messages messages;
    private final List<tech.integrall.archboard.core.permissao.AccessDeniedListener> deniedListeners;

    public ArchBoardExceptionHandler(Messages messages) {
        this(messages, List.of());
    }

    public ArchBoardExceptionHandler(Messages messages,
                                     List<tech.integrall.archboard.core.permissao.AccessDeniedListener> deniedListeners) {
        this.messages = messages;
        this.deniedListeners = List.copyOf(deniedListeners);
    }

    @ExceptionHandler(InvalidDocumentException.class)
    ResponseEntity<Map<String, Object>> invalidDocument(InvalidDocumentException e, HttpServletRequest request) {
        Map<String, Object> body = problem(HttpStatus.UNPROCESSABLE_CONTENT, e.code(), e.params(), request);
        List<Map<String, Object>> violations = e.violations().stream().map(ArchBoardExceptionHandler::violation).toList();
        body.put("violations", violations);
        return respond(HttpStatus.UNPROCESSABLE_CONTENT, body);
    }

    @ExceptionHandler(ArchBoardException.class)
    ResponseEntity<Map<String, Object>> archBoard(ArchBoardException e, HttpServletRequest request) {
        HttpStatus status = statusOf(e);
        if (e instanceof PermissionDeniedException) {
            notifyDenied(request.getRequestURI(), String.valueOf(e.params().get("action")),
                    String.valueOf(e.params().get("type")));
        }
        return respond(status, problem(status, e.code(), e.params(), request));
    }

    /** Corpo ilegível, parâmetro de caminho do tipo errado, corpo ausente. */
    @ExceptionHandler({HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    ResponseEntity<Map<String, Object>> unreadable(Exception e, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, problem(HttpStatus.BAD_REQUEST, REQUEST_INVALID, Map.of(), request));
    }

    /**
     * Qualquer outra falha num controlador do ArchBoard: 500 sem detalhe interno, para que nem mensagem de
     * banco nem pilha cheguem ao cliente.
     */
    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> unexpected(RuntimeException e, HttpServletRequest request) {
        LOG.log(System.Logger.Level.ERROR, "falha inesperada em " + request.getMethod() + " " + request.getRequestURI(), e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR,
                problem(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL, Map.of(), request));
    }

    /** Status por código, quando o tipo da exceção não basta. */
    private static final Map<String, HttpStatus> BY_CODE = Map.ofEntries(
            Map.entry("data.widget.not-found", HttpStatus.NOT_FOUND),
            Map.entry("data.dataset.not-found", HttpStatus.NOT_FOUND),
            Map.entry("data.dataset.not-referenced", HttpStatus.FORBIDDEN),
            Map.entry("data.scope.attribute-missing", HttpStatus.FORBIDDEN),
            Map.entry("data.connection.not-found", HttpStatus.BAD_GATEWAY),
            // API chamada por dataset http (ADR-025): falha da origem, não da requisição.
            Map.entry("dataset.http.redirect", HttpStatus.BAD_GATEWAY),
            Map.entry("dataset.http.status", HttpStatus.BAD_GATEWAY),
            Map.entry("dataset.http.not-json", HttpStatus.BAD_GATEWAY),
            Map.entry("dataset.http.too-large", HttpStatus.BAD_GATEWAY),
            Map.entry("dataset.http.unreachable", HttpStatus.BAD_GATEWAY),
            // Tempo real (ADR-011, adendo; ADR-025).
            Map.entry("stream.limit.subscriptions", HttpStatus.TOO_MANY_REQUESTS),
            Map.entry("dataset.stream.protocol-unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("data.query.failed", HttpStatus.BAD_GATEWAY),
            Map.entry("data.query.timeout", HttpStatus.GATEWAY_TIMEOUT),
            Map.entry("dashboard.conflict", HttpStatus.CONFLICT),
            Map.entry("assistant.disabled", HttpStatus.FORBIDDEN),
            Map.entry("assistant.unavailable", HttpStatus.FORBIDDEN),
            Map.entry("assistant.draft.decided", HttpStatus.CONFLICT),
            Map.entry("assistant.request.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("dataset.key.taken", HttpStatus.CONFLICT),
            Map.entry("asset.type.not-allowed", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
            Map.entry("asset.too-large", HttpStatus.CONTENT_TOO_LARGE),
            Map.entry("asset.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("asset.store.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("template.read-only", HttpStatus.FORBIDDEN),
            Map.entry("package.too-large", HttpStatus.CONTENT_TOO_LARGE),
            Map.entry("package.entries", HttpStatus.BAD_REQUEST),
            Map.entry("package.uncompressed-too-large", HttpStatus.BAD_REQUEST),
            Map.entry("package.compression-ratio", HttpStatus.BAD_REQUEST),
            Map.entry("package.path.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("package.type.not-allowed", HttpStatus.BAD_REQUEST),
            Map.entry("package.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("package.format.unsupported", HttpStatus.BAD_REQUEST),
            Map.entry("package.disabled", HttpStatus.FORBIDDEN),
            Map.entry("package.import.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("package.choice.invalid", HttpStatus.BAD_REQUEST),
            // Incorporação por iframe (ADR-027, item 5): fora do alvo é 403; sem chave de assinatura, 501.
            Map.entry("embed.out-of-target", HttpStatus.FORBIDDEN),
            Map.entry("embed.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("embed.target.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("template.store.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("template.name.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("template.thumbnail.invalid", HttpStatus.BAD_REQUEST),
            Map.entry("dataset.type.not-allowed", HttpStatus.FORBIDDEN),
            Map.entry("secret.key-unknown", HttpStatus.INTERNAL_SERVER_ERROR),
            Map.entry("scope.tenant-mismatch", HttpStatus.FORBIDDEN),
            // Link de exibição (ADR-024): token inválido, revogado ou vencido é 401; outra publicação, 403.
            Map.entry("display.link.invalid", HttpStatus.UNAUTHORIZED),
            Map.entry("display.link.revoked", HttpStatus.UNAUTHORIZED),
            Map.entry("display.link.expired", HttpStatus.UNAUTHORIZED),
            Map.entry("display.link.other-release", HttpStatus.FORBIDDEN),
            Map.entry("display.link.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("schedule.unavailable", HttpStatus.NOT_IMPLEMENTED),
            Map.entry("schedule.disabled", HttpStatus.FORBIDDEN),
            Map.entry("schedule.limit", HttpStatus.CONFLICT));

    private void notifyDenied(String path, String action, String type) {
        for (var listener : deniedListeners) {
            try {
                listener.denied(path, action, type);
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING, "aviso de recusa de permissão falhou", ex);
            }
        }
    }

    static HttpStatus statusOf(ArchBoardException e) {
        HttpStatus byCode = BY_CODE.get(e.code());
        if (byCode != null) {
            return byCode;
        }
        if (e instanceof NotFoundException) {
            return HttpStatus.NOT_FOUND;
        }
        if (e instanceof PermissionDeniedException) {
            return HttpStatus.FORBIDDEN;
        }
        if (e instanceof UnauthenticatedException) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (e instanceof SettingException) {
            return HttpStatus.BAD_REQUEST;
        }
        return HttpStatus.BAD_REQUEST;
    }

    private Map<String, Object> problem(HttpStatus status, String code, Map<String, Object> params,
                                        HttpServletRequest request) {
        Locale locale = messages.choose(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", messages.text(code + ".title", params, locale));
        body.put("status", status.value());
        body.put("code", code);
        body.put("detail", messages.text(code, params, locale));
        body.put("instance", request.getRequestURI());
        params.forEach(body::putIfAbsent);
        return body;
    }

    private static Map<String, Object> violation(Violation v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("path", v.path());
        m.put("code", v.code());
        m.putAll(v.params());
        return m;
    }

    private static ResponseEntity<Map<String, Object>> respond(HttpStatus status, Map<String, Object> body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }
}
