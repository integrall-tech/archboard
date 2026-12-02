package tech.integrall.archboard.core.dados.stream;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.saida.HostResolver;
import tech.integrall.archboard.core.dados.saida.OutboundPolicy;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;

/** Conector WebSocket contra um servidor WebSocket mínimo (RFC 6455), em 127.0.0.1. */
class WebSocketConnectorTest {

    /** Servidor que aceita conexões, guarda o pedido e deixa o teste mandar quadros de texto ou fechar. */
    static final class Servidor implements AutoCloseable {
        final ServerSocket socket;
        final BlockingQueue<Socket> clientes = new LinkedBlockingQueue<>();
        final List<Map<String, String>> pedidos = new CopyOnWriteArrayList<>();
        private final Thread aceitador;

        Servidor() throws IOException {
            socket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            aceitador = new Thread(() -> {
                while (!socket.isClosed()) {
                    try {
                        Socket s = socket.accept();
                        apertarMao(s);
                        clientes.add(s);
                    } catch (IOException e) {
                        return;
                    }
                }
            });
            aceitador.setDaemon(true);
            aceitador.start();
        }

        int porta() {
            return socket.getLocalPort();
        }

        private void apertarMao(Socket s) throws IOException {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
            Map<String, String> pedido = new HashMap<>();
            pedido.put("linha", in.readLine());
            String l;
            while ((l = in.readLine()) != null && !l.isEmpty()) {
                int i = l.indexOf(':');
                pedido.put(l.substring(0, i).trim().toLowerCase(), l.substring(i + 1).trim());
            }
            pedidos.add(pedido);
            String aceite;
            try {
                aceite = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(
                        (pedido.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.ISO_8859_1)));
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
            OutputStream out = s.getOutputStream();
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: " + aceite + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
        }

        static void texto(Socket s, String msg) throws IOException {
            byte[] b = msg.getBytes(StandardCharsets.UTF_8);
            OutputStream out = s.getOutputStream();
            out.write(0x81);
            out.write(b.length);
            out.write(b);
            out.flush();
        }

        @Override
        public void close() throws IOException {
            socket.close();
            for (Socket s : clientes) {
                s.close();
            }
        }
    }

    /** Ouvinte que guarda mensagens e estados. */
    static final class Ouvinte implements StreamConnector.Listener {
        final BlockingQueue<String> mensagens = new LinkedBlockingQueue<>();
        final BlockingQueue<StreamConnector.Status> estados = new LinkedBlockingQueue<>();

        @Override
        public void onMessage(byte[] payload) {
            mensagens.add(new String(payload, StandardCharsets.UTF_8));
        }

        @Override
        public void onStatus(StreamConnector.Status status) {
            estados.add(status);
        }
    }

    private Servidor servidor;
    private final ScheduledExecutorService agenda = Executors.newSingleThreadScheduledExecutor();

    @BeforeEach
    void subir() throws IOException {
        servidor = new Servidor();
    }

    @AfterEach
    void descer() throws IOException {
        servidor.close();
        agenda.shutdownNow();
    }

    private WebSocketConnector conector(boolean bloquear) {
        InMemoryTenantSettingStore store = new InMemoryTenantSettingStore();
        Clock relogio = Clock.systemUTC();
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s",
                "security.block-private-hosts", String.valueOf(bloquear)));
        store.save("t1", "http.allowed-hosts", "[\"127.0.0.1\"]", "root", relogio.instant());
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(store, inst, relogio), inst,
                new RolePermissionEvaluator(), new RecordingAuditSink(), relogio, List.of());
        return new WebSocketConnector(new OutboundPolicy(cfg, HostResolver.SYSTEM), agenda, Duration.ofMillis(50));
    }

    private StoredConnection conexao() {
        return new StoredConnection("ao-vivo", ConnectionKind.WEBSOCKET, "ws://127.0.0.1:" + servidor.porta() + "/api", null,
                "Authorization", null, Clock.systemUTC().instant(), "ana");
    }

    private static final StreamSpec SPEC = new StreamSpec(null, "/eventos", false, 1, null, Map.of(), Map.of());

    @Test
    void conectaComCabecalhoSecretoERecebeMensagens() throws Exception {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(false).subscribe("t1", conexao(), "Bearer segredo-123", SPEC, o);
        Socket cliente = servidor.clientes.poll(5, TimeUnit.SECONDS);
        assertThat(cliente).isNotNull();
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.CONNECTED);
        assertThat(servidor.pedidos.get(0)).containsEntry("authorization", "Bearer segredo-123");
        assertThat(servidor.pedidos.get(0).get("linha")).startsWith("GET /api/eventos ");
        Servidor.texto(cliente, "{\"total\": 1}");
        Servidor.texto(cliente, "{\"total\": 2}");
        assertThat(o.mensagens.poll(5, TimeUnit.SECONDS)).isEqualTo("{\"total\": 1}");
        assertThat(o.mensagens.poll(5, TimeUnit.SECONDS)).isEqualTo("{\"total\": 2}");
        sub.close();
    }

    // Queda e retorno da origem: avisa e reconecta sozinho.
    @Test
    void reconectaQuandoAOrigemCai() throws Exception {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(false).subscribe("t1", conexao(), null, SPEC, o);
        Socket primeiro = servidor.clientes.poll(5, TimeUnit.SECONDS);
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.CONNECTED);
        primeiro.close();
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.RECONNECTING);
        Socket segundo = servidor.clientes.poll(5, TimeUnit.SECONDS);
        assertThat(segundo).isNotNull();
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.CONNECTED);
        Servidor.texto(segundo, "{\"ok\": true}");
        assertThat(o.mensagens.poll(5, TimeUnit.SECONDS)).isEqualTo("{\"ok\": true}");
        sub.close();
        // Fechada, não reconecta.
        segundo.close();
        assertThat(servidor.clientes.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    // A política de saída vale a cada conexão: com o bloqueio ligado, 127.0.0.1 nunca é chamado.
    @Test
    void politicaDeSaidaACadaConexao() throws Exception {
        Ouvinte o = new Ouvinte();
        StreamConnector.Subscription sub = conector(true).subscribe("t1", conexao(), null, SPEC, o);
        assertThat(o.estados.poll(5, TimeUnit.SECONDS)).isEqualTo(StreamConnector.Status.RECONNECTING);
        assertThat(servidor.clientes.poll(500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(servidor.pedidos).isEmpty();
        sub.close();
    }
}
