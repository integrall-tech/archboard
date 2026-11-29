package tech.integrall.archboard.core.dados.conexao;

import java.time.Instant;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;

/**
 * Conexão de dataset {@code sql} como fica guardada: a senha só cifrada.
 *
 * @param key       chave usada pelos datasets ({@code erp-leitura})
 * @param jdbcUrl   URL JDBC, sem credencial
 * @param username  usuário do banco
 * @param secret    senha cifrada, ou {@code null}
 * @param updatedAt última alteração
 * @param updatedBy quem alterou
 */
public record StoredConnection(String key, String jdbcUrl, String username, EncryptedSecret secret,
                               Instant updatedAt, String updatedBy) {
}
