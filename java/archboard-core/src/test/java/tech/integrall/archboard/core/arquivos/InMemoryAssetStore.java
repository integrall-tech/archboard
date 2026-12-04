package tech.integrall.archboard.core.arquivos;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Repositório de arquivos em memória, para os testes. */
public final class InMemoryAssetStore implements AssetStore {

    private record Item(String tenantId, StoredAsset asset, byte[] content) {
    }

    private final Map<String, Item> items = new ConcurrentHashMap<>();

    private static String key(String tenantId, String id) {
        return tenantId + "|" + id;
    }

    @Override
    public void save(String tenantId, StoredAsset asset, byte[] content) {
        items.put(key(tenantId, asset.id()), new Item(tenantId, asset, content.clone()));
    }

    @Override
    public Optional<StoredAsset> find(String tenantId, String id) {
        return Optional.ofNullable(items.get(key(tenantId, id))).map(Item::asset);
    }

    @Override
    public Optional<byte[]> content(String tenantId, String id) {
        return Optional.ofNullable(items.get(key(tenantId, id))).map(i -> i.content().clone());
    }

    @Override
    public List<StoredAsset> list(String tenantId) {
        return items.values().stream().filter(i -> i.tenantId().equals(tenantId)).map(Item::asset)
                .sorted(Comparator.comparing(StoredAsset::createdAt).reversed().thenComparing(StoredAsset::id)).toList();
    }

    @Override
    public boolean delete(String tenantId, String id) {
        return items.remove(key(tenantId, id)) != null;
    }
}
