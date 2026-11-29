package tech.integrall.archboard.core.permissao;

/**
 * Avisado de cada recusa de permissão da API (RFC-001, seção 3), depois que a recusa já virou 403. O
 * adaptador do Archbase o usa para levar a recusa à trilha de segurança dele (ADR-003). Falha aqui não
 * muda a resposta.
 */
@FunctionalInterface
public interface AccessDeniedListener {

    /**
     * @param path         caminho da requisição
     * @param action       ação recusada, como {@code PUBLISH}
     * @param resourceType tipo do recurso, como {@code DASHBOARD}
     */
    void denied(String path, String action, String resourceType);
}
