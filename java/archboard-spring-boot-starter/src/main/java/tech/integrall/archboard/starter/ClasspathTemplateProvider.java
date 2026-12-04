package tech.integrall.archboard.starter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tech.integrall.archboard.core.painel.DashboardFormat;
import tech.integrall.archboard.core.templates.DashboardTemplate;
import tech.integrall.archboard.core.templates.TemplateException;
import tech.integrall.archboard.core.templates.TemplateFiles;
import tech.integrall.archboard.core.templates.TemplateProvider;

/**
 * Templates do produto em {@code classpath*:archboard/templates/*.json} (RFC-004, seção 4), lidos na subida. A
 * miniatura opcional fica ao lado, com o mesmo nome e extensão {@code .png}. Arquivo fora do formato, painel
 * inválido ou id repetido impedem a subida.
 */
final class ClasspathTemplateProvider implements TemplateProvider {

    static final String PATTERN = "classpath*:archboard/templates/*.json";

    private final List<DashboardTemplate> templates;
    private final Map<String, byte[]> thumbnails;

    ClasspathTemplateProvider(ClassLoader loader, DashboardFormat format) {
        List<DashboardTemplate> lidos = new ArrayList<>();
        Map<String, byte[]> miniaturas = new LinkedHashMap<>();
        try {
            for (Resource r : new PathMatchingResourcePatternResolver(loader).getResources(PATTERN)) {
                String nome = r.getFilename();
                DashboardTemplate t;
                try (InputStream in = r.getInputStream()) {
                    t = TemplateFiles.parse(nome, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
                format.read(t.documentJson());
                if (lidos.stream().anyMatch(x -> x.id().equals(t.id()))) {
                    throw new TemplateException(TemplateException.FILE_INVALID, Map.of("file", String.valueOf(nome), "field", "id"));
                }
                lidos.add(t);
                Resource png = r.createRelative(nome.substring(0, nome.length() - ".json".length()) + ".png");
                if (png.exists()) {
                    try (InputStream in = png.getInputStream()) {
                        miniaturas.put(t.id(), in.readAllBytes());
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.templates = List.copyOf(lidos);
        this.thumbnails = Map.copyOf(miniaturas);
    }

    @Override
    public List<DashboardTemplate> templates() {
        return templates;
    }

    @Override
    public Optional<byte[]> thumbnail(String id) {
        return Optional.ofNullable(thumbnails.get(id)).map(byte[]::clone);
    }
}
