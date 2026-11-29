package tech.integrall.archboard.core.dados;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import tech.integrall.archboard.core.dados.execucao.FieldInfo;

/** Resposta de {@code POST /data} (RFC-002, seção 4). */
public record DataResponse(List<FieldInfo> fields, List<Map<String, Object>> rows, Meta meta) {

    /** {@code cached}, {@code generatedAt} e {@code truncated}. */
    public record Meta(boolean cached, Instant generatedAt, boolean truncated) {
    }
}
