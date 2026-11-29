package tech.integrall.archboard.core.painel.armazenamento;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * {@link DashboardStore} em memória, só para testes do núcleo. Passa pela mesma suíte de contrato da
 * implementação JPA.
 */
public final class InMemoryDashboardStore implements DashboardStore {

    private record Key(String tenantId, String id) {
    }

    private final Map<Key, DashboardDraft> drafts = new LinkedHashMap<>();
    private final Map<Key, List<DashboardVersion>> versions = new LinkedHashMap<>();
    private final Map<Key, DashboardRelease> releases = new LinkedHashMap<>();

    @Override
    public synchronized DashboardDraft insert(String tenantId, DashboardDraft draft) {
        Key key = new Key(tenantId, draft.id());
        if (drafts.containsKey(key)) {
            throw new IllegalStateException("painel já existe: " + draft.id());
        }
        drafts.put(key, draft);
        return draft;
    }

    @Override
    public synchronized Optional<DashboardDraft> find(String tenantId, String dashboardId) {
        return Optional.ofNullable(drafts.get(new Key(tenantId, dashboardId)));
    }

    @Override
    public synchronized List<DashboardDraft> list(String tenantId) {
        return drafts.entrySet().stream()
                .filter(e -> e.getKey().tenantId().equals(tenantId))
                .map(Map.Entry::getValue)
                .sorted(Comparator.comparing(DashboardDraft::name).thenComparing(DashboardDraft::id))
                .toList();
    }

    @Override
    public synchronized Optional<DashboardDraft> update(String tenantId, DashboardDraft draft) {
        Key key = new Key(tenantId, draft.id());
        DashboardDraft current = drafts.get(key);
        if (current == null) {
            return Optional.empty();
        }
        DashboardDraft saved = new DashboardDraft(draft.id(), draft.name(), draft.documentJson(), current.createdAt(),
                current.createdBy(), draft.updatedAt(), draft.updatedBy(), current.activeReleaseId());
        drafts.put(key, saved);
        return Optional.of(saved);
    }

    @Override
    public synchronized boolean delete(String tenantId, String dashboardId) {
        Key key = new Key(tenantId, dashboardId);
        if (drafts.remove(key) == null) {
            return false;
        }
        versions.remove(key);
        releases.entrySet().removeIf(e -> e.getKey().tenantId().equals(tenantId)
                && e.getValue().dashboardId().equals(dashboardId));
        return true;
    }

    @Override
    public synchronized DashboardVersion addVersion(String tenantId, DashboardVersion version) {
        Key key = new Key(tenantId, version.dashboardId());
        requireDraft(key);
        List<DashboardVersion> list = versions.computeIfAbsent(key, k -> new ArrayList<>());
        DashboardVersion saved = new DashboardVersion(UUID.randomUUID().toString(), version.dashboardId(),
                list.size() + 1, version.documentJson(), version.label(), version.createdAt(), version.createdBy());
        list.add(saved);
        return saved;
    }

    @Override
    public synchronized List<DashboardVersion> versions(String tenantId, String dashboardId) {
        List<DashboardVersion> list = new ArrayList<>(versions.getOrDefault(new Key(tenantId, dashboardId), List.of()));
        list.sort(Comparator.comparingInt(DashboardVersion::number).reversed());
        return List.copyOf(list);
    }

    @Override
    public synchronized Optional<DashboardVersion> version(String tenantId, String dashboardId, int number) {
        return versions(tenantId, dashboardId).stream().filter(v -> v.number() == number).findFirst();
    }

    @Override
    public synchronized DashboardRelease addRelease(String tenantId, DashboardRelease release) {
        Key draftKey = new Key(tenantId, release.dashboardId());
        DashboardDraft draft = requireDraft(draftKey);
        int next = releases(tenantId, release.dashboardId()).size() + 1;
        DashboardRelease saved = new DashboardRelease(UUID.randomUUID().toString(), release.dashboardId(), next,
                release.documentJson(), release.datasets(), release.targets(), release.publishedAt(), release.publishedBy());
        releases.put(new Key(tenantId, saved.id()), saved);
        drafts.put(draftKey, withActive(draft, saved.id()));
        return saved;
    }

    @Override
    public synchronized Optional<DashboardRelease> release(String tenantId, String releaseId) {
        return Optional.ofNullable(releases.get(new Key(tenantId, releaseId)));
    }

    @Override
    public synchronized List<DashboardRelease> releases(String tenantId, String dashboardId) {
        return releases.entrySet().stream()
                .filter(e -> e.getKey().tenantId().equals(tenantId) && e.getValue().dashboardId().equals(dashboardId))
                .map(Map.Entry::getValue)
                .sorted(Comparator.comparingInt(DashboardRelease::number).reversed())
                .toList();
    }

    @Override
    public synchronized boolean activateRelease(String tenantId, String dashboardId, String releaseId) {
        Key draftKey = new Key(tenantId, dashboardId);
        DashboardDraft draft = drafts.get(draftKey);
        DashboardRelease release = releases.get(new Key(tenantId, releaseId));
        if (draft == null || release == null || !release.dashboardId().equals(dashboardId)) {
            return false;
        }
        drafts.put(draftKey, withActive(draft, releaseId));
        return true;
    }

    @Override
    public synchronized List<DashboardRelease> activeReleasesFor(String tenantId, String slot, String userId, Set<String> roles) {
        return drafts.entrySet().stream()
                .filter(e -> e.getKey().tenantId().equals(tenantId) && e.getValue().activeReleaseId() != null)
                .map(e -> releases.get(new Key(tenantId, e.getValue().activeReleaseId())))
                .filter(r -> r.targets().stream().anyMatch(t -> t.matches(slot, userId, roles)))
                .sorted(Comparator.comparing(DashboardRelease::publishedAt).reversed()
                        .thenComparing(Comparator.comparingInt(DashboardRelease::number).reversed()))
                .toList();
    }

    private DashboardDraft requireDraft(Key key) {
        DashboardDraft draft = drafts.get(key);
        if (draft == null) {
            throw new IllegalStateException("painel inexistente: " + key.id());
        }
        return draft;
    }

    private static DashboardDraft withActive(DashboardDraft d, String releaseId) {
        return new DashboardDraft(d.id(), d.name(), d.documentJson(), d.createdAt(), d.createdBy(), d.updatedAt(),
                d.updatedBy(), releaseId);
    }
}
