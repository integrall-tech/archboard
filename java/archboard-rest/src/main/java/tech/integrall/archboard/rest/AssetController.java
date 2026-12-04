package tech.integrall.archboard.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.integrall.archboard.core.arquivos.AssetService;
import tech.integrall.archboard.core.arquivos.StoredAsset;
import tech.integrall.archboard.core.escopo.Scope;

/**
 * Repositório de arquivos do tenant ({@code /assets}; RFC-003, seção 4). Só traduz HTTP; a regra está em
 * {@link AssetService}. O envio é o corpo bruto da requisição, com o nome na consulta: o limite é o
 * {@code assets.max-size}, e não o do multipart do hospedeiro.
 */
@ArchBoardApi
@RestController
public class AssetController {

    private final AssetService assets;

    public AssetController(AssetService assets) {
        this.assets = assets;
    }

    @PostMapping("/assets")
    public ResponseEntity<StoredAsset> upload(Scope scope, @RequestParam("name") String name, HttpServletRequest request)
            throws IOException {
        StoredAsset a = assets.upload(scope, name, request.getInputStream());
        return ResponseEntity.created(URI.create("assets/" + a.id())).body(a);
    }

    @GetMapping("/assets")
    public List<StoredAsset> list(Scope scope) {
        return assets.list(scope);
    }

    @GetMapping("/assets/{id}/info")
    public StoredAsset info(Scope scope, @PathVariable("id") String id) {
        return assets.info(scope, id);
    }

    /**
     * O conteúdo, com o tipo conferido na gravação. {@code nosniff} impede o navegador de reinterpretar o arquivo, e
     * o CSP isolado impede que ele rode qualquer coisa se for aberto direto.
     */
    @GetMapping("/assets/{id}")
    public ResponseEntity<byte[]> content(Scope scope, @PathVariable("id") String id) {
        StoredAsset a = assets.info(scope, id);
        return conteudo(a, assets.content(scope, id), CacheControl.noCache().cachePrivate());
    }

    /** Resposta com o arquivo, com os cabeçalhos que impedem o navegador de reinterpretá-lo ou executá-lo. */
    static ResponseEntity<byte[]> conteudo(StoredAsset a, byte[] bytes, CacheControl cache) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.mediaType()))
                .cacheControl(cache)
                .eTag("\"" + a.sha256() + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header("Content-Disposition", "inline")
                .body(bytes);
    }

    @DeleteMapping("/assets/{id}")
    public ResponseEntity<Void> delete(Scope scope, @PathVariable("id") String id) {
        assets.delete(scope, id);
        return ResponseEntity.noContent().build();
    }
}
