package tech.integrall.archboard.core.dados.stream;

import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;

/**
 * Conector de uma origem de tempo real (ADR-025, item 1): WebSocket no núcleo, MQTT no módulo
 * {@code archboard-mqtt}. Mantém a conexão aberta, reconecta sozinho e passa cada mensagem ao ouvinte. Antes de
 * cada conexão, aplica a política de saída.
 */
public interface StreamConnector {

    ConnectionKind kind();

    /**
     * Assina a origem.
     *
     * @param tenantId   tenant dono da conexão, para a política de saída
     * @param connection conexão gravada
     * @param secret     senha ou valor do cabeçalho secreto, já decifrado; ou {@code null}
     * @param spec       tópico ou caminho
     * @param listener   recebe as mensagens e o estado da origem
     */
    Subscription subscribe(String tenantId, StoredConnection connection, String secret, StreamSpec spec, Listener listener);

    /** Estado da conexão com a origem. */
    enum Status { CONNECTED, RECONNECTING }

    interface Listener {
        void onMessage(byte[] payload);

        void onStatus(Status status);
    }

    /** Assinatura aberta; fechar encerra a conexão com a origem. */
    interface Subscription extends AutoCloseable {
        @Override
        void close();
    }
}
