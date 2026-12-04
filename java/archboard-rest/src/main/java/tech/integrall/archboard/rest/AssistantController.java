package tech.integrall.archboard.rest;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tech.integrall.archboard.core.assistente.AssistantEvent;
import tech.integrall.archboard.core.assistente.AssistantException;
import tech.integrall.archboard.core.assistente.AssistantService;
import tech.integrall.archboard.core.assistente.AssistantSessionStore;
import tech.integrall.archboard.core.escopo.Scope;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * API de sessões do assistente (RFC-004, seção 2.3). Só traduz HTTP; a regra está em {@link AssistantService}.
 * A resposta de uma mensagem sai por SSE, com os eventos {@code text}, {@code tool}, {@code draft},
 * {@code question}, {@code done} e {@code error}; fechar a conexão cancela a mensagem.
 */
@ArchBoardApi
@RestController
public class AssistantController {

    /** Tempo máximo de uma resposta; o orçamento do tenant costuma encerrar antes. */
    static final Duration DURACAO = Duration.ofMinutes(5);

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final AssistantService assistants;
    private final ExecutorService executor;

    public AssistantController(AssistantService assistants, ExecutorService executor) {
        this.assistants = assistants;
        this.executor = executor;
    }

    public record SessionCreated(String id, String dashboardId) {
    }

    public record MessageView(String role, String text, java.time.Instant createdAt) {
    }

    public record DraftView(String draftId, String summary, JsonNode patch, String decision, java.time.Instant createdAt,
                            java.time.Instant decidedAt) {
    }

    public record SessionView(String id, String dashboardId, List<MessageView> messages, List<DraftView> drafts) {
    }

    /** Corpo: {@code {"dashboardId", "widgetTypes": [...]}}, com o catálogo de widgets do designer. */
    @PostMapping("/assistant/sessions")
    public ResponseEntity<SessionCreated> create(Scope scope, @RequestBody JsonNode body) {
        String dashboardId = text(body, "dashboardId");
        AssistantSessionStore.Session s = assistants.create(scope, dashboardId, body.get("widgetTypes"));
        return ResponseEntity.created(URI.create("assistant/sessions/" + s.id())).body(new SessionCreated(s.id(), s.dashboardId()));
    }

    /** A conversa mais recente do usuário no painel; 204 se não houver. */
    @GetMapping("/assistant/sessions")
    public ResponseEntity<SessionView> latest(Scope scope, @RequestParam("dashboardId") String dashboardId) {
        return assistants.latest(scope, dashboardId)
                .map(v -> ResponseEntity.ok(new SessionView(v.session().id(), v.session().dashboardId(),
                        v.messages().stream().map(m -> new MessageView(m.role(), m.text(), m.createdAt())).toList(),
                        v.drafts().stream().map(AssistantController::draft).toList())))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Corpo: {@code {"text", "selection": ["w1"], "draftId"}}; resposta em SSE. */
    @PostMapping(value = "/assistant/sessions/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter message(Scope scope, @PathVariable("id") String id, @RequestBody JsonNode body, Locale locale) {
        List<String> selection = new ArrayList<>();
        JsonNode sel = body.get("selection");
        if (sel != null && !sel.isNull()) {
            if (!sel.isArray()) {
                throw new AssistantException(AssistantException.INVALID, Map.of("field", "selection"));
            }
            sel.forEach(n -> selection.add(n.asString("")));
        }
        String draftId = body.path("draftId").isString() ? body.get("draftId").asString() : null;
        String text = body.path("text").isString() ? body.get("text").asString() : null;
        // Conferido antes do canal: recusa sai como erro HTTP, não como evento.
        AssistantService.Prepared prepared = assistants.prepare(scope, id, text, selection, draftId,
                locale == null ? null : locale.toLanguageTag());
        SseEmitter emitter = new SseEmitter(DURACAO.toMillis());
        AtomicBoolean closed = new AtomicBoolean();
        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> closed.set(true));
        emitter.onError(e -> closed.set(true));
        executor.execute(() -> {
            try {
                prepared.run(event -> send(emitter, event, closed), closed::get);
                emitter.complete();
            } catch (RuntimeException e) {
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    /** Corpo: {@code {"decision": "accepted" | "discarded"}}. */
    @PostMapping("/assistant/sessions/{id}/drafts/{draftId}/decision")
    public DraftView decide(Scope scope, @PathVariable("id") String id, @PathVariable("draftId") String draftId,
                            @RequestBody JsonNode body) {
        return draft(assistants.decide(scope, id, draftId, body.path("decision").asString(null)));
    }

    // ---------------------------------------------------------------------------------------------

    private static void send(SseEmitter emitter, AssistantEvent event, AtomicBoolean closed) {
        if (closed.get()) {
            return;
        }
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name(event.type()).data(MAPPER.valueToTree(event), MediaType.APPLICATION_JSON));
            }
        } catch (IOException | IllegalStateException e) {
            // O designer fechou a conexão: a mensagem é cancelada pelo próximo passo do assistente.
            closed.set(true);
        }
    }

    private static DraftView draft(AssistantSessionStore.Draft d) {
        return new DraftView(d.id(), d.summary(), MAPPER.readTree(d.patchJson()), d.decision(), d.createdAt(), d.decidedAt());
    }

    private static String text(JsonNode body, String field) {
        JsonNode v = body == null ? null : body.get(field);
        if (v == null || !v.isString() || v.asString().isBlank()) {
            throw new AssistantException(AssistantException.INVALID, Map.of("field", field));
        }
        return v.asString();
    }
}
