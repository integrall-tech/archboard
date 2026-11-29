package tech.integrall.archboard.core.escopo;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * O que o {@link ScopeResolver} recebe de uma requisição, sem depender de Servlet ou Spring.
 *
 * @param method        método HTTP
 * @param path          caminho da requisição
 * @param headers       cabeçalhos, com nome em minúsculas
 * @param nativeRequest a requisição do servidor (por exemplo, {@code HttpServletRequest}), para o
 *                      hospedeiro que precisa dela; o núcleo não a usa
 */
public record RequestContext(String method, String path, Map<String, List<String>> headers, Object nativeRequest) {

    public RequestContext {
        headers = headers == null ? Map.of() : Map.copyOf(headers);
    }

    public Optional<String> header(String name) {
        List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }

    public <T> Optional<T> nativeRequest(Class<T> type) {
        return type.isInstance(nativeRequest) ? Optional.of(type.cast(nativeRequest)) : Optional.empty();
    }
}
