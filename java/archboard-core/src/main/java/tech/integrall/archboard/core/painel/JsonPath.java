package tech.integrall.archboard.core.painel;

/** Monta caminhos JSON no formato {@code $.widgets[2].type}. */
final class JsonPath {

    static final String ROOT = "$";

    private JsonPath() {
    }

    static String field(String parent, String name) {
        return parent + "." + name;
    }

    static String index(String parent, int index) {
        return parent + "[" + index + "]";
    }
}
