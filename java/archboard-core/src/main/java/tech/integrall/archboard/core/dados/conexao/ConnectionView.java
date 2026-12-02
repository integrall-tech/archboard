package tech.integrall.archboard.core.dados.conexao;

import java.time.Instant;

/**
 * Conexão como sai na API: sem senha, valor de cabeçalho nem texto cifrado (spec realtime-data, "Segredos nunca
 * saem do servidor"). {@code hasSecret} diz só se o segredo está definido.
 */
public record ConnectionView(String key, String kind, String url, String username, String secretName, boolean hasSecret,
                             String dialect, Instant updatedAt, String updatedBy) {
}
