package tech.integrall.archboard.core.templates;

import java.util.List;
import java.util.Optional;

/** Templates do tenant (RFC-004, seção 4), com suíte de contrato. Toda leitura é filtrada pelo tenant. */
public interface TemplateStore {

    /** Sem armazenamento: nada listado, e salvar responde {@code template.store.unavailable}. */
    TemplateStore UNAVAILABLE = new TemplateStore() {
        @Override
        public void save(String tenantId, DashboardTemplate template, byte[] thumbnail) {
            throw new TemplateException(TemplateException.STORE_UNAVAILABLE, java.util.Map.of());
        }

        @Override
        public Optional<DashboardTemplate> find(String tenantId, String id) {
            return Optional.empty();
        }

        @Override
        public List<DashboardTemplate> list(String tenantId) {
            return List.of();
        }

        @Override
        public Optional<byte[]> thumbnail(String tenantId, String id) {
            return Optional.empty();
        }

        @Override
        public boolean delete(String tenantId, String id) {
            return false;
        }
    };

    /** @param thumbnail miniatura já conferida, ou {@code null} */
    void save(String tenantId, DashboardTemplate template, byte[] thumbnail);

    Optional<DashboardTemplate> find(String tenantId, String id);

    /** Do mais recente ao mais antigo. */
    List<DashboardTemplate> list(String tenantId);

    Optional<byte[]> thumbnail(String tenantId, String id);

    boolean delete(String tenantId, String id);
}
