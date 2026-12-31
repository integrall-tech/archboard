package tech.integrall.archboard.core.agenda;

import java.time.Duration;
import java.util.Objects;

/**
 * Pedido de desenho de uma publicação (ADR-031, itens 4 a 6). O escopo não vai junto: o renderizador abre a página de
 * desenho com o tíquete, e o núcleo aplica o escopo guardado com ele.
 *
 * @param tenantId  tenant da publicação
 * @param releaseId publicação a desenhar
 * @param ticket    tíquete de desenho, para {@code Authorization: Render}; não sai da instalação
 * @param format    formato do arquivo
 * @param width     largura em pixels do painel em grade; o painel em canvas usa o próprio tamanho
 * @param timeout   tempo máximo do desenho
 * @param locale    idioma do desenho (BCP 47), entre os {@code locales} da instalação; {@code null} deixa o da página
 */
public record RenderRequest(String tenantId, String releaseId, String ticket, ScheduleFormat format, int width,
                            Duration timeout, String locale) {

    public RenderRequest {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(releaseId, "releaseId");
        Objects.requireNonNull(ticket, "ticket");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(timeout, "timeout");
    }

    /** Sem idioma: a página de desenho usa o próprio. */
    public RenderRequest(String tenantId, String releaseId, String ticket, ScheduleFormat format, int width, Duration timeout) {
        this(tenantId, releaseId, ticket, format, width, timeout, null);
    }

    /** Não mostra o tíquete em log nem em mensagem de erro. */
    @Override
    public String toString() {
        return "RenderRequest[tenantId=" + tenantId + ", releaseId=" + releaseId + ", format=" + format + ", width=" + width
                + ", timeout=" + timeout + ", locale=" + locale + "]";
    }
}
