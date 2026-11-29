package tech.integrall.archboard.core.dados.conexao;

import java.time.Instant;

/** Conexão como sai na API: sem senha nem texto cifrado (spec data-access, "Segredo não volta na API"). */
public record ConnectionView(String key, String type, String jdbcUrl, String username, boolean hasSecret,
                             String dialect, Instant updatedAt, String updatedBy) {
}
