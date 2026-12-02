package tech.integrall.archboard.core.painel.exibicao;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Links de exibição em memória, para os testes do núcleo e da API. */
public final class InMemoryDisplayLinkStore implements DisplayLinkStore {

    private final Map<String, DisplayLink> porId = new ConcurrentHashMap<>();

    @Override
    public DisplayLink save(DisplayLink link) {
        porId.put(link.id(), link);
        return link;
    }

    @Override
    public Optional<DisplayLink> find(String tenantId, String id) {
        return Optional.ofNullable(porId.get(id)).filter(l -> l.tenantId().equals(tenantId));
    }

    @Override
    public Optional<DisplayLink> findByTokenHash(String tokenHash) {
        return porId.values().stream().filter(l -> l.tokenHash().equals(tokenHash)).findFirst();
    }

    @Override
    public List<DisplayLink> list(String tenantId, String releaseId) {
        return porId.values().stream().filter(l -> l.tenantId().equals(tenantId) && l.releaseId().equals(releaseId))
                .sorted(Comparator.comparing(DisplayLink::createdAt).reversed()).toList();
    }

    /** Tudo o que foi gravado, para conferir que o token não está lá. */
    public List<DisplayLink> all() {
        return List.copyOf(porId.values());
    }
}
