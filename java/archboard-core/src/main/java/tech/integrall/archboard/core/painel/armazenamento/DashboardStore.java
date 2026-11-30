package tech.integrall.archboard.core.painel.armazenamento;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Armazenamento de painéis, versões e publicações (RFC-001, seção 3).
 *
 * <p>Contrato que toda implementação cumpre, verificado pela suíte de contrato:
 * <ul>
 *   <li>toda operação recebe o tenant e só enxerga registros desse tenant; registro de outro tenant
 *       se comporta como inexistente (dashboard-model, "Isolamento por tenant no armazenamento");</li>
 *   <li>publicação e versão gravadas não mudam mais;</li>
 *   <li>o armazenamento guarda o documento como recebeu, sem interpretar; validar é com o núcleo.</li>
 * </ul>
 */
public interface DashboardStore {

    /** Grava um painel novo. O {@code id} vem do núcleo. */
    DashboardDraft insert(String tenantId, DashboardDraft draft);

    Optional<DashboardDraft> find(String tenantId, String dashboardId);

    /** Painéis do tenant, por nome. */
    List<DashboardDraft> list(String tenantId);

    /**
     * Substitui nome, documento e dados de alteração do rascunho. Criação e publicação ativa não mudam.
     *
     * @return o rascunho gravado, ou vazio se não existe no tenant
     */
    Optional<DashboardDraft> update(String tenantId, DashboardDraft draft);

    /**
     * Grava o rascunho só se a última gravação ainda for a de {@code expectedUpdatedAt}, comparada em
     * microssegundos (ADR-023). Implementações devem fazer a conferência e a gravação de forma atômica; a
     * implementação padrão abaixo serve a armazenamentos de um processo só.
     *
     * @return o rascunho gravado, ou vazio se o painel não existe no tenant ou mudou desde a leitura
     */
    default Optional<DashboardDraft> updateIfUnchanged(String tenantId, DashboardDraft draft, Instant expectedUpdatedAt) {
        synchronized (this) {
            return find(tenantId, draft.id())
                    .filter(current -> current.revision().equals(DashboardDraft.revisionOf(expectedUpdatedAt)))
                    .flatMap(current -> update(tenantId, draft));
        }
    }

    /** Exclui o painel com versões, publicações e destinos. Devolve falso se não existe no tenant. */
    boolean delete(String tenantId, String dashboardId);

    /** Acrescenta uma versão; o armazenamento atribui {@code id} e o próximo {@code number}. */
    DashboardVersion addVersion(String tenantId, DashboardVersion version);

    /** Versões do painel, da mais recente para a mais antiga. */
    List<DashboardVersion> versions(String tenantId, String dashboardId);

    Optional<DashboardVersion> version(String tenantId, String dashboardId, int number);

    /**
     * Acrescenta uma publicação e a torna a ativa do painel, na mesma transação; o armazenamento atribui
     * {@code id} e o próximo {@code number}.
     */
    DashboardRelease addRelease(String tenantId, DashboardRelease release);

    Optional<DashboardRelease> release(String tenantId, String releaseId);

    /** Publicações do painel, da mais recente para a mais antiga. */
    List<DashboardRelease> releases(String tenantId, String dashboardId);

    /**
     * Torna ativa uma publicação existente do painel.
     *
     * @return falso se painel ou publicação não existem no tenant, ou se a publicação é de outro painel
     */
    boolean activateRelease(String tenantId, String dashboardId, String releaseId);

    /**
     * Publicações ativas cujo destino alcança o usuário no slot, da mais recente para a mais antiga
     * (RFC-004, seção 3: "qual publicação está no slot X para este usuário"). Com {@code slot} nulo,
     * vale qualquer slot. A regra de alcance é {@link ReleaseTarget#matches}.
     */
    List<DashboardRelease> activeReleasesFor(String tenantId, String slot, String userId, Set<String> roles);
}
