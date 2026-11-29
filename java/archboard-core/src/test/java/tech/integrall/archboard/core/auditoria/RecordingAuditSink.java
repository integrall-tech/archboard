package tech.integrall.archboard.core.auditoria;

import java.util.ArrayList;
import java.util.List;

/** {@link AuditSink} que guarda os eventos em memória, para os testes. */
public final class RecordingAuditSink implements AuditSink {

    private final List<AuditEvent> events = new ArrayList<>();

    @Override
    public synchronized void record(AuditEvent event) {
        events.add(event);
    }

    public synchronized List<AuditEvent> events() {
        return List.copyOf(events);
    }

    public synchronized List<String> types() {
        return events.stream().map(AuditEvent::type).toList();
    }
}
