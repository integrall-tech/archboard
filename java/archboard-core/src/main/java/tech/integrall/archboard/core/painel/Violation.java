package tech.integrall.archboard.core.painel;

import java.util.Map;
import java.util.Objects;

/**
 * Um problema encontrado num documento de painel.
 *
 * <p>Não carrega texto de interface. O {@code code} é estável e o frontend o traduz; os valores que a
 * mensagem cita (o limite, o valor esperado) vão em {@code params} (RFC-001, seção 5).
 *
 * @param path   caminho JSON do campo com problema, como {@code $.widgets[2].type}
 * @param code   código estável, como {@code required} ou {@code minimum}
 * @param params valores citados pela mensagem
 */
public record Violation(String path, String code, Map<String, Object> params) {

    public Violation {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(code, "code");
        params = params == null ? Map.of() : Map.copyOf(params);
    }

    public static Violation of(String path, String code) {
        return new Violation(path, code, Map.of());
    }

    public static Violation of(String path, String code, String param, Object value) {
        return new Violation(path, code, Map.of(param, value));
    }
}
