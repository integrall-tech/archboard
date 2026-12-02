package tech.integrall.archboard.core.dados.stream;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import tech.integrall.archboard.core.configuracao.SettingsCatalog;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.dados.conexao.ConnectionKind;
import tech.integrall.archboard.core.dados.conexao.ConnectionStore;
import tech.integrall.archboard.core.dados.conexao.StoredConnection;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.execucao.DataQueryException;
import tech.integrall.archboard.core.dados.execucao.ScopeBinding;
import tech.integrall.archboard.core.dados.http.JsonPathLite;
import tech.integrall.archboard.core.seguranca.SecretCipher;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ponte de tempo real no servidor (ADR-011 e adendo). Uma assinatura por tenant e dataset, compartilhada entre os
 * espectadores e encerrada {@code stream.grace-period} depois do último sair. Guarda a última mensagem
 * ({@code replace}) ou a janela ({@code append}) e a envia a quem conecta. Cada mensagem passa pelo escopo de cada
 * espectador antes de sair: tenant pelo {@code tenantField} e atributo pelo {@code attributeFields}. Limites do
 * tenant: assinaturas simultâneas e mensagens por segundo, com amostragem acima do limite.
 */
public final class StreamHub implements AutoCloseable {

    /** Evento para o espectador: {@code data} (com {@code id}) ou {@code status}. */
    public record Event(long id, String type, Map<String, Object> data) {
    }

    /** Quem recebe os eventos (o canal SSE). Exceção ao enviar tira o espectador. */
    @FunctionalInterface
    public interface Viewer {
        void send(Event event) throws Exception;
    }

    /** Espectador aberto; fechar o tira da assinatura. */
    public interface Handle extends AutoCloseable {
        @Override
        void close();
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Map<ConnectionKind, StreamConnector> connectors;
    private final ConnectionStore connections;
    private final SecretCipher cipher;
    private final TenantSettings settings;
    private final Clock clock;
    private final ScheduledExecutorService scheduler;
    private final Map<Key, Assinatura> assinaturas = new ConcurrentHashMap<>();

    public StreamHub(Collection<StreamConnector> connectors, ConnectionStore connections, SecretCipher cipher,
                     TenantSettings settings, Clock clock, ScheduledExecutorService scheduler) {
        Map<ConnectionKind, StreamConnector> m = new HashMap<>();
        // O primeiro de cada protocolo vale: o hospedeiro troca um conector registrando o dele com prioridade.
        connectors.forEach(c -> m.putIfAbsent(c.kind(), c));
        this.connectors = Map.copyOf(m);
        this.connections = Objects.requireNonNull(connections, "connections");
        this.cipher = Objects.requireNonNull(cipher, "cipher");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    private record Key(String tenantId, String dataset) {
    }

    private record Entrada(long id, Map<String, Object> row, String tenant, Map<String, String> atributos) {
    }

    private record Espectador(Viewer viewer, ScopeBinding binding) {
    }

    /** Quantas assinaturas abertas (para testes e métricas). */
    public int subscriptions() {
        return assinaturas.size();
    }

    /**
     * Abre um espectador.
     *
     * @param lastEventId último evento recebido (retomada), ou {@code null}
     */
    public Handle open(String tenantId, DatasetDefinition def, ScopeBinding binding, Long lastEventId, Viewer viewer) {
        Key key = new Key(tenantId, def.key());
        Assinatura a;
        Espectador e = new Espectador(viewer, binding);
        // Entrar sob o mesmo bloqueio do fechamento por carência: ninguém entra numa assinatura que está fechando.
        synchronized (assinaturas) {
            a = assinaturas.get(key);
            if (a == null) {
                long doTenant = assinaturas.keySet().stream().filter(k -> k.tenantId().equals(tenantId)).count();
                int max = settings.get(tenantId, SettingsCatalog.STREAM_MAX_SUBSCRIPTIONS);
                if (doTenant >= max) {
                    throw new StreamException(StreamException.LIMIT_SUBSCRIPTIONS, Map.of("max", max));
                }
                a = new Assinatura(key, def);
                a.conectar();
                assinaturas.put(key, a);
            }
            a.entrar(e, lastEventId);
        }
        Assinatura assinatura = a;
        return () -> assinatura.sair(e);
    }

    @Override
    public void close() {
        synchronized (assinaturas) {
            assinaturas.values().forEach(Assinatura::encerrar);
            assinaturas.clear();
        }
    }

    private final class Assinatura implements StreamConnector.Listener {
        private final Key key;
        private final DatasetDefinition def;
        private final StreamSpec spec;
        private final Deque<Entrada> janela = new ArrayDeque<>();
        private final Set<Espectador> espectadores = new CopyOnWriteArraySet<>();
        private long seq;
        private StreamConnector.Subscription origem;
        private StreamConnector.Status status = StreamConnector.Status.RECONNECTING;
        private ScheduledFuture<?> fechamento;
        // Limite de mensagens: janela fixa de um segundo.
        private long segundo = -1;
        private int entregues;
        private boolean amostrando;
        private Entrada pendente;
        private ScheduledFuture<?> descarga;

        Assinatura(Key key, DatasetDefinition def) {
            this.key = key;
            this.def = def;
            this.spec = StreamSpec.of(def);
        }

        void conectar() {
            StoredConnection conn = connections.find(key.tenantId(), def.connection())
                    .orElseThrow(() -> new DataQueryException(DataQueryException.CONNECTION_NOT_FOUND,
                            Map.of("dataset", def.key(), "connection", String.valueOf(def.connection()))));
            StreamConnector connector = Optional.ofNullable(connectors.get(conn.kind()))
                    .filter(c -> conn.kind() == ConnectionKind.MQTT || conn.kind() == ConnectionKind.WEBSOCKET)
                    .orElseThrow(() -> new StreamException(StreamException.PROTOCOL_UNAVAILABLE, Map.of("kind", conn.kind().value())));
            String secret = conn.secret() == null ? null : cipher.decrypt(key.tenantId(), conn.secret());
            origem = connector.subscribe(key.tenantId(), conn, secret, spec, this);
        }

        synchronized void entrar(Espectador e, Long lastEventId) {
            if (fechamento != null) {
                fechamento.cancel(false);
                fechamento = null;
            }
            espectadores.add(e);
            enviar(e, new Event(0, "status", Map.of("state", estado())));
            List<Entrada> visiveis = janela.stream().filter(x -> visivel(x, e.binding())).toList();
            Entrada primeira = janela.peekFirst();
            if (spec.append() && lastEventId != null && primeira != null && lastEventId >= primeira.id() - 1) {
                // Retomada sem lacuna: só o que chegou depois.
                for (Entrada x : visiveis) {
                    if (x.id() > lastEventId) {
                        enviar(e, dados(x.id(), List.of(x.row()), false));
                    }
                }
                return;
            }
            if (!visiveis.isEmpty()) {
                List<Map<String, Object>> rows = spec.append() ? visiveis.stream().map(Entrada::row).toList()
                        : List.of(visiveis.get(visiveis.size() - 1).row());
                enviar(e, dados(visiveis.get(visiveis.size() - 1).id(), rows, true));
            }
        }

        synchronized void sair(Espectador e) {
            espectadores.remove(e);
            if (espectadores.isEmpty() && fechamento == null) {
                Duration carencia = settings.get(key.tenantId(), SettingsCatalog.STREAM_GRACE_PERIOD);
                fechamento = scheduler.schedule(this::fecharSeVazia, carencia.toMillis(), TimeUnit.MILLISECONDS);
            }
        }

        private void fecharSeVazia() {
            synchronized (assinaturas) {
                synchronized (this) {
                    if (espectadores.isEmpty()) {
                        encerrar();
                        assinaturas.remove(key, this);
                    }
                }
            }
        }

        void encerrar() {
            if (origem != null) {
                origem.close();
                origem = null;
            }
            if (descarga != null) {
                descarga.cancel(false);
            }
        }

        @Override
        public void onMessage(byte[] payload) {
            JsonNode msg;
            try {
                msg = MAPPER.readTree(payload);
            } catch (JacksonException e) {
                return;
            }
            if (msg == null || (!msg.isObject() && !msg.isArray())) {
                return;
            }
            synchronized (this) {
                Entrada x = new Entrada(++seq, linha(msg), spec.tenantField() == null ? null
                        : StreamSpec.texto(spec.tenantField(), msg).orElse(null), atributos(msg));
                janela.addLast(x);
                while (janela.size() > spec.window()) {
                    janela.removeFirst();
                }
                long agora = clock.millis() / 1000;
                if (agora != segundo) {
                    segundo = agora;
                    entregues = 0;
                }
                int max = settings.get(key.tenantId(), SettingsCatalog.STREAM_MAX_MESSAGES_PER_SECOND);
                if (entregues < max) {
                    entregues++;
                    distribuir(x);
                    return;
                }
                // Acima do limite: amostragem (ADR-011, adendo, item 6).
                if (!amostrando) {
                    amostrando = true;
                    espectadores.forEach(e -> enviar(e, new Event(0, "status", Map.of("state", "limited"))));
                }
                if (!spec.append()) {
                    pendente = x;
                    if (descarga == null || descarga.isDone()) {
                        long espera = 1000 - clock.millis() % 1000;
                        descarga = scheduler.schedule(this::descarregar, espera, TimeUnit.MILLISECONDS);
                    }
                }
            }
        }

        private synchronized void descarregar() {
            if (pendente == null) {
                return;
            }
            long agora = clock.millis() / 1000;
            if (agora != segundo) {
                segundo = agora;
                entregues = 0;
            }
            entregues++;
            Entrada x = pendente;
            pendente = null;
            distribuir(x);
        }

        private void distribuir(Entrada x) {
            boolean amostrado = amostrando;
            amostrando = false;
            for (Espectador e : espectadores) {
                if (visivel(x, e.binding())) {
                    Event ev = dados(x.id(), List.of(x.row()), !spec.append());
                    if (amostrado) {
                        Map<String, Object> d = new LinkedHashMap<>(ev.data());
                        d.put("sampled", true);
                        ev = new Event(ev.id(), ev.type(), d);
                    }
                    enviar(e, ev);
                }
            }
        }

        @Override
        public synchronized void onStatus(StreamConnector.Status s) {
            status = s;
            espectadores.forEach(e -> enviar(e, new Event(0, "status", Map.of("state", estado()))));
        }

        private String estado() {
            return status == StreamConnector.Status.CONNECTED ? "connected" : "reconnecting";
        }

        private Event dados(long id, List<Map<String, Object>> rows, boolean reset) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("mode", spec.append() ? "append" : "replace");
            // Janela do append: o cliente descarta o que passar dela (spec realtime-data, "Modos de entrega").
            d.put("window", spec.window());
            d.put("reset", reset);
            d.put("rows", rows);
            d.put("sampled", false);
            return new Event(id, "data", d);
        }

        private void enviar(Espectador e, Event ev) {
            try {
                e.viewer().send(ev);
            } catch (Exception falha) {
                espectadores.remove(e);
            }
        }

        /** Escopo por mensagem (ADR-011, adendo, item 3). */
        private boolean visivel(Entrada x, ScopeBinding b) {
            if (spec.tenantField() != null && !key.tenantId().equals(x.tenant())) {
                return false;
            }
            if (def.scope().byAttribute() && !b.bypassed()) {
                String valor = x.atributos().get(def.scope().attribute());
                if (valor == null) {
                    return false;
                }
                Object meu = b.attributeValue();
                if (meu instanceof Collection<?> lista) {
                    return lista.stream().anyMatch(v -> valor.equals(String.valueOf(v)));
                }
                return valor.equals(String.valueOf(meu));
            }
            return true;
        }

        private Map<String, Object> linha(JsonNode msg) {
            Map<String, Object> row = new LinkedHashMap<>();
            if (spec.fields().isEmpty()) {
                if (msg.isObject()) {
                    msg.properties().forEach(e -> row.put(e.getKey(), valor(e.getValue())));
                }
            } else {
                spec.fields().forEach((nome, p) -> row.put(nome, valor(p.first(msg).orElse(null))));
            }
            return row;
        }

        private Map<String, String> atributos(JsonNode msg) {
            Map<String, String> out = new HashMap<>();
            for (Map.Entry<String, JsonPathLite> e : spec.attributeFields().entrySet()) {
                StreamSpec.texto(e.getValue(), msg).ifPresent(v -> out.put(e.getKey(), v));
            }
            return out;
        }
    }

    private static Object valor(JsonNode n) {
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isNumber()) {
            return n.numberValue();
        }
        if (n.isBoolean()) {
            return n.asBoolean();
        }
        if (n.isString()) {
            return n.asString();
        }
        return MAPPER.convertValue(n, Object.class);
    }
}
