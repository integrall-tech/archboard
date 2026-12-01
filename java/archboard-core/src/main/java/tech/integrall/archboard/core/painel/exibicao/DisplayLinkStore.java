package tech.integrall.archboard.core.painel.exibicao;

import java.util.List;
import java.util.Optional;

/**
 * Armazenamento dos links de exibição (ADR-024). A implementação padrão é JPA ({@code archboard-jpa}); o
 * hospedeiro pode fornecer outra. Toda leitura por id é filtrada pelo tenant; a busca pelo hash do token é a
 * única sem tenant, porque é o token que identifica o link.
 */
public interface DisplayLinkStore {

    /** Grava (cria ou substitui) o link. */
    DisplayLink save(DisplayLink link);

    Optional<DisplayLink> find(String tenantId, String id);

    /** Link pelo hash SHA-256 do token. */
    Optional<DisplayLink> findByTokenHash(String tokenHash);

    /** Links de uma publicação, do mais recente ao mais antigo. */
    List<DisplayLink> list(String tenantId, String releaseId);

    /**
     * Sem armazenamento de links (hospedeiro que fornece as próprias lojas e não esta): a funcionalidade fica
     * desligada. Nenhum token é reconhecido, e criar um link responde {@code display.link.unavailable}. O resto
     * do ArchBoard funciona normalmente.
     */
    DisplayLinkStore UNAVAILABLE = new DisplayLinkStore() {
        @Override
        public DisplayLink save(DisplayLink link) {
            throw new DisplayLinkException(DisplayLinkException.UNAVAILABLE, java.util.Map.of());
        }

        @Override
        public Optional<DisplayLink> find(String tenantId, String id) {
            return Optional.empty();
        }

        @Override
        public Optional<DisplayLink> findByTokenHash(String tokenHash) {
            return Optional.empty();
        }

        @Override
        public List<DisplayLink> list(String tenantId, String releaseId) {
            return List.of();
        }
    };
}
