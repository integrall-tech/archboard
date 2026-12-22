package tech.integrall.archboard.starter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;
import tech.integrall.archboard.core.agenda.ScheduleRunner;

/**
 * Verificação periódica do envio agendado (ADR-031, item 8): a cada {@code schedule.poll-interval}, executa as
 * ocorrências vencidas e as novas tentativas; uma vez por hora, apaga o histórico antigo. Só sobe com
 * {@code schedule.available}. Com várias instâncias, a reserva no banco garante uma execução por ocorrência.
 */
final class ScheduleWorker implements SmartLifecycle {

    private static final System.Logger LOG = System.getLogger(ScheduleWorker.class.getName());
    private static final Duration PURGE_EVERY = Duration.ofHours(1);

    private final ScheduleRunner runner;
    private final Duration interval;
    private final Clock clock;
    private ScheduledExecutorService executor;
    private Instant lastPurge = Instant.MIN;

    ScheduleWorker(ScheduleRunner runner, Duration interval, Clock clock) {
        this.runner = runner;
        this.interval = interval;
        this.clock = clock;
    }

    /** Uma rodada; pública no pacote para o teste. */
    void tick() {
        try {
            runner.runDue();
            runner.runRetries();
            Instant now = clock.instant();
            if (lastPurge.plus(PURGE_EVERY).isBefore(now)) {
                runner.purgeHistory();
                lastPurge = now;
            }
        } catch (RuntimeException e) {
            // Uma rodada com falha (banco fora do ar, por exemplo) não derruba a verificação; a próxima tenta de novo.
            LOG.log(System.Logger.Level.WARNING, "falha na verificação do envio agendado", e);
        }
    }

    @Override
    public synchronized void start() {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "archboard-schedule");
            t.setDaemon(true);
            return t;
        });
        long ms = interval.toMillis();
        executor.scheduleWithFixedDelay(this::tick, ms, ms, TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return executor != null;
    }
}
