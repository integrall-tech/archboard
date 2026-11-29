package tech.integrall.archboard.core.auditoria;

/**
 * Destino dos eventos de auditoria (RFC-001, seção 3). A implementação padrão grava em tabela; o
 * hospedeiro pode trocar pela sua. Falha ao gravar não pode ser engolida em silêncio: a implementação
 * lança a exceção e quem chamou decide.
 */
public interface AuditSink {

    void record(AuditEvent event);
}
