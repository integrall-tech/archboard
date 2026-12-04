package tech.integrall.archboard.core.templates;

import java.util.List;
import tech.integrall.archboard.core.painel.armazenamento.DashboardDraft;

/** Painel criado a partir do template, com o relatório de datasets (RFC-004, seção 4). */
public record AppliedTemplate(DashboardDraft dashboard, List<String> presentDatasets, List<String> missingDatasets) {
}
