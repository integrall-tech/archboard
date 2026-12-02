package tech.integrall.archboard.core.dados.http;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * Subconjunto de JSONPath do dataset {@code http} (RFC-002, seção 3.1), sem dependência: {@code $} (a raiz),
 * {@code .campo}, {@code ['campo']}, {@code [n]} e {@code [*]}. Sem filtros, recursão nem expressões.
 */
public final class JsonPathLite {

    private sealed interface Passo permits Campo, Indice, Todos {
    }

    private record Campo(String nome) implements Passo {
    }

    private record Indice(int n) implements Passo {
    }

    private record Todos() implements Passo {
    }

    private final String texto;
    private final List<Passo> passos;

    private JsonPathLite(String texto, List<Passo> passos) {
        this.texto = texto;
        this.passos = List.copyOf(passos);
    }

    @Override
    public String toString() {
        return texto;
    }

    /** Lê o caminho; inválido devolve vazio. */
    public static Optional<JsonPathLite> parse(String texto) {
        if (texto == null || !texto.startsWith("$")) {
            return Optional.empty();
        }
        List<Passo> passos = new ArrayList<>();
        int i = 1;
        int n = texto.length();
        while (i < n) {
            char c = texto.charAt(i);
            if (c == '.') {
                int j = i + 1;
                while (j < n && (Character.isLetterOrDigit(texto.charAt(j)) || texto.charAt(j) == '_' || texto.charAt(j) == '-')) {
                    j++;
                }
                if (j == i + 1) {
                    return Optional.empty();
                }
                passos.add(new Campo(texto.substring(i + 1, j)));
                i = j;
            } else if (c == '[') {
                int fim = texto.indexOf(']', i);
                if (fim < 0) {
                    return Optional.empty();
                }
                String dentro = texto.substring(i + 1, fim).trim();
                if (dentro.equals("*")) {
                    passos.add(new Todos());
                } else if (dentro.length() >= 2 && dentro.startsWith("'") && dentro.endsWith("'")) {
                    String nome = dentro.substring(1, dentro.length() - 1);
                    if (nome.isEmpty() || nome.contains("'")) {
                        return Optional.empty();
                    }
                    passos.add(new Campo(nome));
                } else if (dentro.matches("\\d{1,9}")) {
                    passos.add(new Indice(Integer.parseInt(dentro)));
                } else {
                    return Optional.empty();
                }
                i = fim + 1;
            } else {
                return Optional.empty();
            }
        }
        return Optional.of(new JsonPathLite(texto, passos));
    }

    /** Nós que o caminho alcança a partir de {@code raiz}; {@code [*]} expande arrays e objetos. */
    public List<JsonNode> eval(JsonNode raiz) {
        List<JsonNode> atuais = new ArrayList<>();
        if (raiz != null) {
            atuais.add(raiz);
        }
        for (Passo p : passos) {
            List<JsonNode> proximos = new ArrayList<>();
            for (JsonNode no : atuais) {
                if (p instanceof Campo c) {
                    JsonNode f = no.isObject() ? no.get(c.nome()) : null;
                    if (f != null) {
                        proximos.add(f);
                    }
                } else if (p instanceof Indice x) {
                    if (no.isArray() && x.n() < no.size()) {
                        proximos.add(no.get(x.n()));
                    }
                } else if (no.isArray() || no.isObject()) {
                    no.values().forEach(proximos::add);
                }
            }
            atuais = proximos;
        }
        return atuais;
    }

    /** Primeiro nó alcançado, ou vazio. */
    public Optional<JsonNode> first(JsonNode raiz) {
        List<JsonNode> r = eval(raiz);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }
}
