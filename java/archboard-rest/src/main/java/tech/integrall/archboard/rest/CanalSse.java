package tech.integrall.archboard.rest;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tech.integrall.archboard.core.dados.stream.StreamHub;

/**
 * Canal SSE de um espectador (ADR-011): eventos {@code data} com {@code id} (para a retomada por
 * {@code Last-Event-ID}) e {@code status}, mais um comentário a cada {@link #BATIMENTO} para proxies não
 * fecharem a conexão parada. O canal dura {@link #DURACAO}; o cliente reconecta com {@code Last-Event-ID}.
 */
final class CanalSse {

    static final Duration BATIMENTO = Duration.ofSeconds(20);
    static final Duration DURACAO = Duration.ofMinutes(30);

    private CanalSse() {
    }

    /**
     * @param abrir abre o espectador com o {@link StreamHub.Viewer} do canal; exceção (recusa) sai como erro da
     *              requisição, antes de o canal começar
     */
    static SseEmitter abrir(ScheduledExecutorService agenda, Function<StreamHub.Viewer, StreamHub.Handle> abrir) {
        SseEmitter emitter = new SseEmitter(DURACAO.toMillis());
        StreamHub.Viewer viewer = ev -> {
            SseEmitter.SseEventBuilder e = SseEmitter.event().name(ev.type()).data(ev.data(), MediaType.APPLICATION_JSON);
            if (ev.id() > 0) {
                e = e.id(Long.toString(ev.id()));
            }
            synchronized (emitter) {
                emitter.send(e);
            }
        };
        StreamHub.Handle handle = abrir.apply(viewer);
        ScheduledFuture<?> batimento = agenda.scheduleAtFixedRate(() -> {
            try {
                synchronized (emitter) {
                    emitter.send(SseEmitter.event().comment(""));
                }
            } catch (IOException | IllegalStateException e) {
                handle.close();
            }
        }, BATIMENTO.toMillis(), BATIMENTO.toMillis(), TimeUnit.MILLISECONDS);
        Runnable fim = () -> {
            batimento.cancel(false);
            handle.close();
        };
        emitter.onCompletion(fim);
        emitter.onTimeout(fim);
        emitter.onError(e -> fim.run());
        return emitter;
    }

    /** {@code Last-Event-ID} da retomada; inválido conta como ausente. */
    static Long ultimoEvento(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
