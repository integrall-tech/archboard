package tech.integrall.archboard.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.pacotes.PackageException;
import tech.integrall.archboard.core.pacotes.PackageReport;
import tech.integrall.archboard.core.pacotes.PackageService;
import tools.jackson.databind.JsonNode;

/**
 * Pacotes (RFC-004, seção 5). Só traduz HTTP; a regra está em {@link PackageService}. O pacote vai no corpo bruto
 * da requisição: o limite é o {@code packages.max-size}, e não o do multipart do hospedeiro.
 */
@ArchBoardApi
@RestController
public class PackageController {

    private final PackageService packages;

    public PackageController(PackageService packages) {
        this.packages = packages;
    }

    /** Corpo: {@code {"dashboardIds": ["..."]}}; resposta: o ZIP para baixar. */
    @PostMapping("/packages/export")
    public ResponseEntity<byte[]> export(Scope scope, @RequestBody JsonNode body) {
        List<String> ids = new ArrayList<>();
        JsonNode n = body.path("dashboardIds");
        if (!n.isArray()) {
            throw new PackageException(PackageException.INVALID, Map.of("entry", "dashboardIds", "reason", "array"));
        }
        n.forEach(x -> ids.add(x.asString()));
        PackageService.ExportedPackage p = packages.export(scope, ids);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip")).cacheControl(CacheControl.noStore())
                .header("Content-Disposition", ContentDisposition.attachment().filename(p.fileName()).build().toString())
                .body(p.content());
    }

    /**
     * O ZIP no corpo, de novo, e a escolha por painel na consulta: {@code ?choice=<id>:copy&choice=<id2>:replace}
     * ({@code copy}, {@code replace} ou {@code skip}). Grava tudo ou nada (ADR-028).
     */
    @PostMapping("/packages/import")
    public tech.integrall.archboard.core.pacotes.PackageImportResult importPackage(Scope scope,
            @org.springframework.web.bind.annotation.RequestParam(value = "choice", required = false) List<String> choice,
            HttpServletRequest request) throws IOException {
        Map<String, String> escolhas = new java.util.LinkedHashMap<>();
        for (String c : choice == null ? List.<String>of() : choice) {
            int i = c.lastIndexOf(':');
            if (i <= 0) {
                throw new PackageException(PackageException.CHOICE_INVALID, Map.of("dashboard", c, "allowed", List.of("copy", "replace", "skip")));
            }
            escolhas.put(c.substring(0, i), c.substring(i + 1));
        }
        return packages.importPackage(scope, request.getInputStream(), escolhas);
    }

    /** O ZIP no corpo; devolve o relatório sem gravar nada. */
    @PostMapping("/packages/analyze")
    public PackageReport analyze(Scope scope, HttpServletRequest request) throws IOException {
        return packages.analyze(scope, request.getInputStream());
    }
}
