package tech.integrall.archboard.core.templates;

import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Arquivo de template do produto (RFC-004, seção 4):
 * <pre>{"format": "archboard-template", "formatVersion": 1, "id": "gestor-comercial", "name": "Visão do gestor comercial",
 *  "category": "Vendas", "dashboard": { ...painel... }}</pre>
 * O id ganha o prefixo {@code product:}; o {@code id} do painel, se houver, é descartado.
 */
public final class TemplateFiles {

    public static final String FORMAT = "archboard-template";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private TemplateFiles() {
    }

    /**
     * @param origem nome do arquivo, só para a mensagem de erro
     * @throws TemplateException {@code template.file.invalid}
     */
    public static DashboardTemplate parse(String origem, String json) {
        JsonNode n;
        try {
            n = JSON.readTree(json);
        } catch (RuntimeException e) {
            throw invalid(origem, "json");
        }
        if (!FORMAT.equals(n.path("format").asString(null)) || n.path("formatVersion").asInt(0) != 1) {
            throw invalid(origem, "format");
        }
        String id = n.path("id").asString(null);
        String name = n.path("name").asString(null);
        if (id == null || !id.matches("[a-z0-9][a-z0-9._-]{0,99}") || name == null || name.isBlank()) {
            throw invalid(origem, "id/name");
        }
        if (!(n.get("dashboard") instanceof ObjectNode dashboard)) {
            throw invalid(origem, "dashboard");
        }
        dashboard.remove("id");
        return new DashboardTemplate("product:" + id, DashboardTemplate.PRODUCT, name.strip(),
                n.path("category").asString(null), dashboard.toString(), null, null);
    }

    private static TemplateException invalid(String origem, String campo) {
        return new TemplateException(TemplateException.FILE_INVALID, Map.of("file", origem, "field", campo));
    }
}
