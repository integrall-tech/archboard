package tech.integrall.archboard.core.pacotes;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import tech.integrall.archboard.core.arquivos.AssetTypes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Formato do pacote (ADR-012, item 6, e adendo de 04/12/2026): ZIP com {@code manifest.json},
 * {@code dashboards/<id>.json}, {@code datasets/<chave>.json} e {@code assets/<id>.<ext>}. A leitura recusa o pacote
 * inteiro ao primeiro limite estourado, caminho suspeito ou tipo não permitido, sem gravar nada.
 */
public final class PackageFormat {

    public static final String FORMAT = "archboard-package";
    /** Versão do formato que este núcleo lê e escreve. */
    public static final int FORMAT_VERSION = 1;
    public static final String MANIFEST = "manifest.json";

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern NOME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,99}");
    private static final Map<String, String> EXTENSAO = Map.of(AssetTypes.PNG, "png", AssetTypes.JPEG, "jpg", AssetTypes.WEBP, "webp",
            AssetTypes.WOFF2, "woff2", AssetTypes.WOFF, "woff", AssetTypes.TTF, "ttf");

    private PackageFormat() {
    }

    // ---------------------------------------------------------------------------------------------
    // Escrita

    /**
     * @param dashboards painéis por id, no JSON da versão atual
     * @param datasets   definições de dataset do tenant por chave, sem segredo
     */
    public static byte[] write(String editorVersion, String exportedAt, Map<String, NamedDashboard> dashboards,
                               Map<String, JsonNode> datasets, List<PackageAsset> assets) {
        ObjectNode manifest = JSON.createObjectNode();
        manifest.put("format", FORMAT);
        manifest.put("formatVersion", FORMAT_VERSION);
        manifest.put("editorVersion", editorVersion);
        manifest.put("exportedAt", exportedAt);
        ArrayNode ds = manifest.putArray("dashboards");
        dashboards.forEach((id, d) -> ds.addObject().put("id", id).put("name", d.name()).put("schemaVersion", d.schemaVersion()));
        ArrayNode keys = manifest.putArray("datasets");
        datasets.keySet().forEach(keys::add);
        ArrayNode paths = manifest.putArray("assets");
        assets.forEach(a -> paths.add(a.path()));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, MANIFEST, JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest));
            for (Map.Entry<String, NamedDashboard> e : dashboards.entrySet()) {
                put(zip, "dashboards/" + e.getKey() + ".json", e.getValue().json().getBytes(StandardCharsets.UTF_8));
            }
            for (Map.Entry<String, JsonNode> e : datasets.entrySet()) {
                put(zip, "datasets/" + e.getKey() + ".json", JSON.writeValueAsBytes(e.getValue()));
            }
            for (PackageAsset a : assets) {
                put(zip, a.path(), a.content());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Caminho do arquivo no pacote pelo id e pelo tipo. */
    public static String assetPath(String id, String mediaType) {
        return "assets/" + id + "." + EXTENSAO.getOrDefault(mediaType, "bin");
    }

    /** Painel para a escrita: JSON, nome e versão do esquema. */
    public record NamedDashboard(String json, String name, int schemaVersion) {
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    // ---------------------------------------------------------------------------------------------
    // Leitura

    /** Lê o pacote inteiro dentro dos limites. */
    public static PackageContents read(InputStream in, PackageLimits limits) {
        byte[] zipBytes;
        try {
            zipBytes = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, limits.maxSize() + 1));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (zipBytes.length > limits.maxSize()) {
            throw new PackageException(PackageException.TOO_LARGE, Map.of("limit", limits.maxSize(), "setting", "packages.max-size"));
        }
        if (zipBytes.length == 0) {
            throw invalid("zip", "empty");
        }
        Map<String, byte[]> files = new LinkedHashMap<>();
        Set<String> nomes = new HashSet<>();
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (++count > limits.maxEntries()) {
                    throw new PackageException(PackageException.TOO_MANY_ENTRIES,
                            Map.of("limit", limits.maxEntries(), "setting", "packages.max-entries"));
                }
                String name = e.getName();
                if (!nomes.add(name)) {
                    throw path(name);
                }
                if (e.isDirectory()) {
                    if (!List.of("dashboards/", "datasets/", "assets/").contains(name)) {
                        throw path(name);
                    }
                    continue;
                }
                checkPath(name);
                byte[] content = readLimited(zip, name, limits, total);
                total += content.length;
                long compressed = e.getCompressedSize();
                if (content.length > 0 && compressed > 0 && content.length / compressed > limits.maxCompressionRatio()) {
                    throw ratio(name, limits);
                }
                files.put(name, content);
            }
        } catch (ZipException e) {
            throw invalid("zip", "format");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (total / zipBytes.length > limits.maxCompressionRatio()) {
            throw ratio("*", limits);
        }
        return contents(files);
    }

    private static byte[] readLimited(ZipInputStream zip, String name, PackageLimits limits, long already) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long lidos = already;
        int n;
        while ((n = zip.read(buf)) > 0) {
            lidos += n;
            if (lidos > limits.maxUncompressedSize()) {
                throw new PackageException(PackageException.UNCOMPRESSED_TOO_LARGE,
                        Map.of("limit", limits.maxUncompressedSize(), "setting", "packages.max-uncompressed-size", "entry", name));
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Só caminhos relativos conhecidos, sem {@code ..}, sem barra invertida e um nível abaixo da pasta. */
    private static void checkPath(String name) {
        if (name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains(":") || name.contains("\0")) {
            throw path(name);
        }
        String[] partes = name.split("/", -1);
        for (String p : partes) {
            if (p.isEmpty() || p.equals(".") || p.equals("..")) {
                throw path(name);
            }
        }
        if (partes.length == 1 ? !name.equals(MANIFEST)
                : partes.length != 2 || !List.of("dashboards", "datasets", "assets").contains(partes[0])) {
            throw path(name);
        }
    }

    private static PackageContents contents(Map<String, byte[]> files) {
        byte[] m = files.get(MANIFEST);
        if (m == null) {
            throw invalid(MANIFEST, "missing");
        }
        JsonNode manifest = json(MANIFEST, m);
        String editorVersion = manifest.path("editorVersion").asString("");
        if (!FORMAT.equals(manifest.path("format").asString(null)) || !manifest.path("formatVersion").isIntegralNumber()) {
            throw invalid(MANIFEST, "format");
        }
        int formatVersion = manifest.path("formatVersion").asInt();
        if (formatVersion > FORMAT_VERSION) {
            throw new PackageException(PackageException.FORMAT_UNSUPPORTED,
                    Map.of("formatVersion", formatVersion, "supported", FORMAT_VERSION, "editorVersion", editorVersion));
        }
        if (formatVersion < 1) {
            throw invalid(MANIFEST, "formatVersion");
        }

        Set<String> usados = new HashSet<>(Set.of(MANIFEST));
        Map<String, String> dashboards = new LinkedHashMap<>();
        for (JsonNode d : array(manifest, "dashboards")) {
            String id = d.path("id").asString(null);
            String file = "dashboards/" + id + ".json";
            if (id == null || !NOME.matcher(id).matches() || !files.containsKey(file) || dashboards.containsKey(id)) {
                throw invalid(MANIFEST, "dashboards");
            }
            json(file, files.get(file));
            dashboards.put(id, new String(files.get(file), StandardCharsets.UTF_8));
            usados.add(file);
        }
        Map<String, JsonNode> datasets = new LinkedHashMap<>();
        for (JsonNode k : array(manifest, "datasets")) {
            String key = k.asString(null);
            String file = "datasets/" + key + ".json";
            if (key == null || !files.containsKey(file) || datasets.containsKey(key)) {
                throw invalid(MANIFEST, "datasets");
            }
            datasets.put(key, json(file, files.get(file)));
            usados.add(file);
        }
        Map<String, PackageAsset> assets = new LinkedHashMap<>();
        for (JsonNode p : array(manifest, "assets")) {
            String path = p.asString(null);
            if (path == null || !files.containsKey(path) || !path.startsWith("assets/")) {
                throw invalid(MANIFEST, "assets");
            }
            String file = path.substring("assets/".length());
            String id = file.contains(".") ? file.substring(0, file.lastIndexOf('.')) : file;
            if (!NOME.matcher(id).matches() || assets.containsKey(id)) {
                throw invalid(MANIFEST, "assets");
            }
            byte[] content = files.get(path);
            String type = AssetTypes.detect(content).orElseThrow(() ->
                    new PackageException(PackageException.TYPE_NOT_ALLOWED, Map.of("entry", path, "allowed", List.copyOf(AssetTypes.ALLOWED))));
            assets.put(id, new PackageAsset(path, id, type, content));
            usados.add(path);
        }
        // Arquivo fora do manifesto: o pacote não traz nada que não declare.
        for (String f : files.keySet()) {
            if (!usados.contains(f)) {
                if (f.startsWith("assets/") && AssetTypes.detect(files.get(f)).isEmpty()) {
                    throw new PackageException(PackageException.TYPE_NOT_ALLOWED, Map.of("entry", f, "allowed", List.copyOf(AssetTypes.ALLOWED)));
                }
                throw invalid(f, "not-in-manifest");
            }
        }
        return new PackageContents(formatVersion, editorVersion, manifest.path("exportedAt").asString(null), dashboards, datasets, assets);
    }

    private static List<JsonNode> array(JsonNode manifest, String field) {
        JsonNode n = manifest.get(field);
        if (n == null || n.isNull()) {
            return List.of();
        }
        if (!n.isArray()) {
            throw invalid(MANIFEST, field);
        }
        List<JsonNode> out = new ArrayList<>();
        n.forEach(out::add);
        return out;
    }

    private static JsonNode json(String file, byte[] content) {
        try {
            JsonNode n = JSON.readTree(content);
            if (n == null || !n.isObject()) {
                throw invalid(file, "json");
            }
            return n;
        } catch (RuntimeException e) {
            if (e instanceof PackageException pe) {
                throw pe;
            }
            throw invalid(file, "json");
        }
    }

    private static PackageException path(String name) {
        return new PackageException(PackageException.PATH_INVALID, Map.of("entry", name));
    }

    private static PackageException ratio(String name, PackageLimits limits) {
        return new PackageException(PackageException.COMPRESSION_RATIO,
                Map.of("entry", name, "limit", limits.maxCompressionRatio(), "setting", "packages.max-compression-ratio"));
    }

    private static PackageException invalid(String file, String reason) {
        return new PackageException(PackageException.INVALID, Map.of("entry", file, "reason", reason));
    }
}
