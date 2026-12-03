package tech.integrall.archboard.core.assistente;

/** Códigos estáveis da validação de patch (ADR-009, adendo de 03/12/2026, item 4; RFC-004, seção 2.2). */
public final class PatchCodes {

    /** Patch ou operação fora do formato, ou painel resultante fora do esquema (a regra violada vai em {@code rule}). */
    public static final String SCHEMA = "assistant.patch.schema";
    /** Tipo de widget fora do catálogo da sessão ou desligado em {@code widgets.enabled-types}. */
    public static final String WIDGET_TYPE = "assistant.patch.widget-type";
    /** Dataset inexistente ou invisível ao usuário. */
    public static final String DATASET = "assistant.patch.dataset";
    /** Widget sobreposto a outro no layout em grade. */
    public static final String OVERLAP = "assistant.patch.overlap";
    /** Caminho de {@code updateWidget} fora de {@code props.}, {@code data.}, {@code style.} e {@code placement.}. */
    public static final String PATH_NOT_ALLOWED = "assistant.patch.path-not-allowed";
    /** Operação aponta para widget que não existe no painel nem no próprio patch. */
    public static final String WIDGET_NOT_FOUND = "assistant.patch.widget-not-found";

    private PatchCodes() {
    }
}
