package tech.integrall.archboard.rest;

import java.util.List;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.painel.destino.ReleaseTargetSearch;
import tech.integrall.archboard.core.painel.destino.TargetKind;
import tech.integrall.archboard.core.painel.destino.TargetOption;

/**
 * {@code GET /release-targets?kind=role|user|slot&q=&limit=} (ADR-023): papéis, usuários e slots para o
 * destino da publicação, pelo {@code TargetDirectory} do hospedeiro. Só traduz HTTP.
 */
@ArchBoardApi
@RestController
public class ReleaseTargetController {

    private final ReleaseTargetSearch search;

    public ReleaseTargetController(ReleaseTargetSearch search) {
        this.search = search;
    }

    @GetMapping("/release-targets")
    public List<TargetOption> search(Scope scope, @RequestParam("kind") String kind,
                                     @RequestParam(value = "q", required = false) String query,
                                     @RequestParam(value = "limit", required = false) Integer limit) {
        return search.search(scope, kind(kind), query, limit);
    }

    private static TargetKind kind(String text) {
        try {
            return TargetKind.valueOf(text.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("kind");
        }
    }

    /** Parâmetro com valor fora do aceito: 400 {@code request.invalid}, como os demais erros de requisição. */
    static final class InvalidRequestException extends tech.integrall.archboard.core.erro.ArchBoardException {
        InvalidRequestException(String param) {
            super(ArchBoardExceptionHandler.REQUEST_INVALID, java.util.Map.of("param", param));
        }
    }
}
