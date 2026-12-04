package tech.integrall.archboard.core.templates;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Templates do tenant em memória, para os testes. */
public final class InMemoryTemplateStore implements TemplateStore {

    private record Item(String tenantId, DashboardTemplate template, byte[] thumbnail) {
    }

    private final Map<String, Item> items = new ConcurrentHashMap<>();

    @Override
    public void save(String tenantId, DashboardTemplate template, byte[] thumbnail) {
        items.put(tenantId + "|" + template.id(), new Item(tenantId, template, thumbnail == null ? null : thumbnail.clone()));
    }

    @Override
    public Optional<DashboardTemplate> find(String tenantId, String id) {
        return Optional.ofNullable(items.get(tenantId + "|" + id)).map(Item::template);
    }

    @Override
    public List<DashboardTemplate> list(String tenantId) {
        return items.values().stream().filter(i -> i.tenantId().equals(tenantId)).map(Item::template)
                .sorted(Comparator.comparing(DashboardTemplate::createdAt).reversed().thenComparing(DashboardTemplate::id)).toList();
    }

    @Override
    public Optional<byte[]> thumbnail(String tenantId, String id) {
        return Optional.ofNullable(items.get(tenantId + "|" + id)).map(Item::thumbnail).map(byte[]::clone);
    }

    @Override
    public boolean delete(String tenantId, String id) {
        return items.remove(tenantId + "|" + id) != null;
    }
}
