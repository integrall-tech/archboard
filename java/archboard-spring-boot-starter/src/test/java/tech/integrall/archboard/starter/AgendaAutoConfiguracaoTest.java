package tech.integrall.archboard.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.agenda.DashboardRenderer;
import tech.integrall.archboard.core.agenda.DeliveryStatus;
import tech.integrall.archboard.core.agenda.DeliveryStore;
import tech.integrall.archboard.core.agenda.Frequency;
import tech.integrall.archboard.core.agenda.Recurrence;
import tech.integrall.archboard.core.agenda.RenderedFile;
import tech.integrall.archboard.core.agenda.Schedule;
import tech.integrall.archboard.core.agenda.ScheduleFormat;
import tech.integrall.archboard.core.agenda.ScheduleRunner;
import tech.integrall.archboard.core.agenda.ScheduleStore;
import tech.integrall.archboard.render.ChromiumRenderer;

/** Tarefa 5.1 (ADR-031): verificação periódica, executor e desenho padrão pelo starter. */
class AgendaAutoConfiguracaoTest {

    @Test
    void verificacaoPeriodicaSoComAFuncaoNaInstalacao() {
        ApiDeTeste.runner().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).hasSingleBean(ScheduleRunner.class);
            assertThat(ctx).doesNotHaveBean(ScheduleWorker.class);
        });
        AgendaApiTest.comAgenda().withPropertyValues("archboard.schedule.poll-interval=1m").run(ctx -> {
            assertThat(ctx).hasNotFailed();
            ScheduleWorker worker = ctx.getBean(ScheduleWorker.class);
            assertThat(worker.isRunning()).isTrue();

            // Uma rodada executa a ocorrência vencida: o painel não existe, e o histórico registra o motivo.
            Instant vencida = Instant.now().minusSeconds(60);
            ctx.getBean(ScheduleStore.class).save(new Schedule("s1", "t1", "sem-painel",
                    new Recurrence(Frequency.DAILY, null, null, LocalTime.of(7, 0)), ScheduleFormat.PNG, List.of("rev-a"), "email",
                    true, vencida, "ana", vencida, vencida));
            worker.tick();
            assertThat(ctx.getBean(DeliveryStore.class).list("t1", "s1", 10)).singleElement().satisfies(r -> {
                assertThat(r.status()).isEqualTo(DeliveryStatus.SKIPPED);
                assertThat(r.errorCode()).isEqualTo(ScheduleRunner.NO_RELEASE);
            });
            assertThat(ctx.getBean(ScheduleStore.class).find("t1", "s1").orElseThrow().nextRunAt()).isAfter(Instant.now());
        });
    }

    @Test
    void desenhoPadraoComOModuloEOsParametros() {
        // Sem os parâmetros, não há desenho padrão.
        ApiDeTeste.runner().run(ctx -> assertThat(ctx).doesNotHaveBean(DashboardRenderer.class));
        ApiDeTeste.runner().withPropertyValues("archboard.render.chromium-path=/usr/bin/chromium",
                "archboard.render.page-url=https://erp.exemplo/archboard/snapshot", "archboard.render.max-concurrent=3")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(DashboardRenderer.class)).isInstanceOf(ChromiumRenderer.class);
                });
        // O do hospedeiro vence.
        DashboardRenderer proprio = r -> new RenderedFile(new byte[0], "image/png");
        ApiDeTeste.runner().withPropertyValues("archboard.render.chromium-path=/usr/bin/chromium",
                "archboard.render.page-url=https://erp.exemplo/archboard/snapshot")
                .withBean(DashboardRenderer.class, () -> proprio)
                .run(ctx -> assertThat(ctx.getBean(DashboardRenderer.class)).isSameAs(proprio));
    }
}
