package tech.integrall.archboard.core.dados.conexao;

import java.time.Instant;
import java.util.Objects;
import tech.integrall.archboard.core.seguranca.EncryptedSecret;

/**
 * Conexão de dataset como fica guardada: o segredo só cifrado (ADR-025, item 3).
 *
 * @param key        chave usada pelos datasets ({@code erp-leitura})
 * @param kind       tipo: JDBC, HTTP, WebSocket ou MQTT
 * @param url        URL JDBC, URL base HTTP, URL WebSocket ou endereço do broker; sem credencial
 * @param username   usuário do banco ou do broker; {@code null} em HTTP e WebSocket
 * @param secretName nome do cabeçalho secreto em HTTP e WebSocket ({@code Authorization}); {@code null} nos outros
 * @param secret     senha ou valor do cabeçalho, cifrado; ou {@code null}
 * @param updatedAt  última alteração
 * @param updatedBy  quem alterou
 */
public record StoredConnection(String key, ConnectionKind kind, String url, String username, String secretName,
                               EncryptedSecret secret, Instant updatedAt, String updatedBy) {

    public StoredConnection {
        Objects.requireNonNull(kind, "kind");
    }
}
