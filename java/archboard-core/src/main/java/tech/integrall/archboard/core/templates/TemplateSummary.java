package tech.integrall.archboard.core.templates;

import java.util.List;

/**
 * Template na galeria: o que o cartão mostra, com os datasets que existem e os que faltam no tenant de quem vê.
 *
 * @param mode {@code grid} ou {@code canvas}
 */
public record TemplateSummary(String id, String source, String name, String category, String mode, int widgetCount,
                              List<String> datasets, List<String> missingDatasets, boolean thumbnail) {
}
