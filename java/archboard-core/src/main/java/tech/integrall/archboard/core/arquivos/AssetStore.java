package tech.integrall.archboard.core.arquivos;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Repositório de arquivos por tenant (RFC-003, seção 4; ADR-012). A implementação padrão grava no banco do
 * ArchBoard ({@code archboard-jpa}, {@code assets.store = database}); o hospedeiro pode fornecer outra
 * ({@code custom}), que passa na suíte de contrato. Toda leitura é filtrada pelo tenant.
 */
public interface AssetStore {

    /** Sem repositório: toda operação responde {@code asset.store.unavailable}. */
    AssetStore UNAVAILABLE = new AssetStore() {
        private AssetException off() {
            return new AssetException(AssetException.STORE_UNAVAILABLE, Map.of());
        }

        @Override
        public void save(String tenantId, StoredAsset asset, byte[] content) {
            throw off();
        }

        @Override
        public Optional<StoredAsset> find(String tenantId, String id) {
            throw off();
        }

        @Override
        public Optional<byte[]> content(String tenantId, String id) {
            throw off();
        }

        @Override
        public List<StoredAsset> list(String tenantId) {
            throw off();
        }

        @Override
        public boolean delete(String tenantId, String id) {
            throw off();
        }
    };

    void save(String tenantId, StoredAsset asset, byte[] content);

    Optional<StoredAsset> find(String tenantId, String id);

    /** O conteúdo do arquivo; vazio se não existe no tenant. */
    Optional<byte[]> content(String tenantId, String id);

    /** Arquivos do tenant, do mais recente ao mais antigo. */
    List<StoredAsset> list(String tenantId);

    /** @return falso se não havia arquivo com esse id no tenant */
    boolean delete(String tenantId, String id);
}
