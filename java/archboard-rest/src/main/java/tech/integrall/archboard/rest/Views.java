package tech.integrall.archboard.rest;

import java.time.Instant;
import java.util.List;
import tech.integrall.archboard.core.dados.catalogo.CatalogEntry;
import tech.integrall.archboard.core.dados.definicao.DatasetDefinition;
import tech.integrall.archboard.core.dados.definicao.OutputField;
import tech.integrall.archboard.core.dados.definicao.ParamOption;
import tech.integrall.archboard.core.dados.definicao.ParamSpec;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;
import tech.integrall.archboard.core.painel.armazenamento.DashboardRelease;
import tech.integrall.archboard.core.painel.armazenamento.DashboardVersion;
import tech.integrall.archboard.core.painel.armazenamento.ReleaseTarget;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Formas de saída da API. O documento do painel sai como objeto JSON, com os campos que vieram. */
final class Views {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private Views() {
    }

    /** Item da lista de painéis; {@code layoutMode} e {@code targets} da publicação ativa (ADR-023). */
    record DashboardSummary(String id, String name, Instant updatedAt, String updatedBy, String activeReleaseId,
                            Integer activeReleaseNumber, String layoutMode, List<ReleaseTarget> targets) {
    }

    /** Rascunho; {@code revision} é a mesma do cabeçalho {@code ETag} (ADR-023). */
    record DashboardView(String id, String name, Instant createdAt, String createdBy, Instant updatedAt,
                         String updatedBy, String activeReleaseId, String revision, JsonNode document) {
    }

    record VersionView(String id, int number, String label, Instant createdAt, String createdBy, JsonNode document) {
    }

    record ReleaseView(String id, String dashboardId, int number, List<String> datasets, List<ReleaseTarget> targets,
                       Instant publishedAt, String publishedBy, JsonNode document) {
    }

    record ParamView(String name, String type, boolean required, List<ParamOption> options) {
    }

    record DatasetView(String key, String name, String type, String origin, String tenantRule, boolean byAttribute,
                       String attribute, List<ParamView> params, List<OutputField> output, JsonNode document) {
    }

    static DashboardSummary summary(tech.integrall.archboard.core.painel.DashboardListing l) {
        DashboardDraft d = l.draft();
        return new DashboardSummary(d.id(), d.name(), d.updatedAt(), d.updatedBy(), d.activeReleaseId(),
                l.activeReleaseNumber(), l.layoutMode(), l.targets());
    }

    static DashboardView dashboard(DashboardDraft d) {
        return new DashboardView(d.id(), d.name(), d.createdAt(), d.createdBy(), d.updatedAt(), d.updatedBy(),
                d.activeReleaseId(), d.revision(), MAPPER.readTree(d.documentJson()));
    }

    static VersionView version(DashboardVersion v, boolean withDocument) {
        return new VersionView(v.id(), v.number(), v.label(), v.createdAt(), v.createdBy(),
                withDocument ? MAPPER.readTree(v.documentJson()) : null);
    }

    static ReleaseView release(DashboardRelease r, boolean withDocument) {
        return new ReleaseView(r.id(), r.dashboardId(), r.number(), r.datasets(), r.targets(), r.publishedAt(),
                r.publishedBy(), withDocument ? MAPPER.readTree(r.documentJson()) : null);
    }

    /**
     * Dataset do catálogo. A definição completa (com o SQL) só vai para quem gere datasets; os demais veem o
     * contrato: chave, parâmetros e campos de saída.
     */
    static DatasetView dataset(CatalogEntry e, boolean withDefinition) {
        DatasetDefinition d = e.definition();
        List<ParamView> params = d.params().stream().map(Views::param).toList();
        return new DatasetView(d.key(), d.name(), d.type().value(), e.origin().name(), d.scope().tenant().value(),
                d.scope().byAttribute(), d.scope().attribute(), params, d.output(),
                withDefinition ? d.document() : null);
    }

    private static ParamView param(ParamSpec p) {
        return new ParamView(p.name(), p.type().value(), p.required(), p.options());
    }
}
