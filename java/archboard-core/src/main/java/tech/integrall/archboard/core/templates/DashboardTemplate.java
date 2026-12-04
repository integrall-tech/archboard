package tech.integrall.archboard.core.templates;

import java.time.Instant;
import java.util.Objects;

/**
 * Template: um painel sem tenant (RFC-004, seção 4). Os datasets aparecem por chave no documento.
 *
 * @param source       {@code product} (do hospedeiro, só leitura) ou {@code tenant}
 * @param documentJson painel sem {@code id}, na versão do esquema em que foi gravado; migra na leitura
 * @param createdAt    nulo nos templates do produto
 */
public record DashboardTemplate(String id, String source, String name, String category, String documentJson,
                                Instant createdAt, String createdBy) {

    public static final String PRODUCT = "product";
    public static final String TENANT = "tenant";

    public DashboardTemplate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(documentJson, "documentJson");
    }
}
