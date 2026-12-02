package tech.integrall.archboard.core.dados.conexao;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/** Tipo de conexão de dataset (ADR-025, item 3), com os esquemas de URL que cada um aceita. */
public enum ConnectionKind {
    JDBC("jdbc", Set.of()),
    HTTP("http", Set.of("http", "https")),
    WEBSOCKET("websocket", Set.of("ws", "wss")),
    MQTT("mqtt", Set.of("tcp", "ssl", "mqtt", "mqtts"));

    private final String value;
    private final Set<String> schemes;

    ConnectionKind(String value, Set<String> schemes) {
        this.value = value;
        this.schemes = schemes;
    }

    public String value() {
        return value;
    }

    /** Esquemas aceitos na URL; a JDBC é conferida pelo prefixo {@code jdbc:}. */
    public Set<String> schemes() {
        return schemes;
    }

    /** Conexão de saída para a rede (todas menos JDBC): obedece à política de saída. */
    public boolean outbound() {
        return this != JDBC;
    }

    /** Leva cabeçalho secreto (nome e valor) em vez de usuário e senha. */
    public boolean secretHeader() {
        return this == HTTP || this == WEBSOCKET;
    }

    public static Optional<ConnectionKind> of(String value) {
        return Arrays.stream(values()).filter(k -> k.value.equals(value)).findFirst();
    }
}
