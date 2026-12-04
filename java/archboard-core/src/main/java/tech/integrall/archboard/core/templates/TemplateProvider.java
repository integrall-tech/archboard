package tech.integrall.archboard.core.templates;

import java.util.List;
import java.util.Optional;

/**
 * Templates do produto (RFC-004, seção 4), entregues pelo hospedeiro: arquivos {@code archboard/templates/*.json} no
 * classpath (o starter lê) ou um bean próprio. Só leitura; os ids não se repetem.
 */
public interface TemplateProvider {

    TemplateProvider NONE = new TemplateProvider() {
        @Override
        public List<DashboardTemplate> templates() {
            return List.of();
        }

        @Override
        public Optional<byte[]> thumbnail(String id) {
            return Optional.empty();
        }
    };

    /** Templates com {@code source = product}. */
    List<DashboardTemplate> templates();

    /** Miniatura (PNG, JPEG ou WebP), se houver. */
    Optional<byte[]> thumbnail(String id);
}
