package tech.integrall.archboard.core.dados.http;

import java.util.Map;
import tech.integrall.archboard.core.erro.ArchBoardException;

/** Falha da API chamada por um dataset {@code http}. 502 para o widget; nenhum corpo da API sai daqui. */
public class HttpDataException extends ArchBoardException {

    /** Resposta 3xx: o núcleo não segue redirecionamento (ADR-025, item 5). */
    public static final String REDIRECT = "dataset.http.redirect";
    /** Resposta fora de 2xx. Extensão: {@code status}. */
    public static final String STATUS = "dataset.http.status";
    /** Resposta que não é {@code application/json} ou não é JSON válido. */
    public static final String NOT_JSON = "dataset.http.not-json";
    /** Resposta acima de {@code http.max-response-size}. */
    public static final String TOO_LARGE = "dataset.http.too-large";
    /** Não foi possível falar com a API (rede, TLS). */
    public static final String UNREACHABLE = "dataset.http.unreachable";

    public HttpDataException(String code, Map<String, Object> params) {
        super(code, params);
    }
}
