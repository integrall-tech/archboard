package tech.integrall.archboard.core.pacotes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.arquivos.AssetTypes;
import tools.jackson.databind.json.JsonMapper;

/** Leitura segura do pacote (ADR-012, adendo de 04/12/2026, item 4; spec packaging, "Leitura segura de pacotes"). */
class PackageFormatTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    static final PackageLimits LIMITES = new PackageLimits(10_000_000, 100, 50_000_000, 100);
    static final String MANIFESTO = "{\"format\": \"archboard-package\", \"formatVersion\": 1, \"editorVersion\": \"0.7.0\","
            + " \"dashboards\": [{\"id\": \"p1\", \"name\": \"Vendas\", \"schemaVersion\": 1}], \"datasets\": [], \"assets\": []}";

    static byte[] zip(Map<String, byte[]> entradas) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> e : entradas.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    static Map<String, byte[]> basico() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("manifest.json", MANIFESTO.getBytes(StandardCharsets.UTF_8));
        m.put("dashboards/p1.json", "{\"schemaVersion\": 1}".getBytes(StandardCharsets.UTF_8));
        return m;
    }

    static String codigo(byte[] zip, PackageLimits limites) {
        try {
            PackageFormat.read(new ByteArrayInputStream(zip), limites);
            return "aceito";
        } catch (PackageException e) {
            return e.code();
        }
    }

    @Test
    void idaEVolta() {
        byte[] z = PackageFormat.write("0.7.0", "2026-12-04T10:00:00Z",
                Map.of("p1", new PackageFormat.NamedDashboard("{\"schemaVersion\":1,\"name\":\"Vendas\"}", "Vendas", 1)),
                Map.of("vendas.total", JsonMapper.builder().build().readTree("{\"key\":\"vendas.total\",\"type\":\"static\"}")),
                List.of(new PackageAsset(PackageFormat.assetPath("a1", AssetTypes.PNG), "a1", AssetTypes.PNG, PNG)));
        PackageContents c = PackageFormat.read(new ByteArrayInputStream(z), LIMITES);
        assertThat(c.formatVersion()).isEqualTo(1);
        assertThat(c.editorVersion()).isEqualTo("0.7.0");
        assertThat(c.dashboards()).containsOnlyKeys("p1");
        assertThat(c.datasets()).containsOnlyKeys("vendas.total");
        assertThat(c.assets().get("a1").path()).isEqualTo("assets/a1.png");
        assertThat(c.assets().get("a1").content()).isEqualTo(PNG);
    }

    // Cenário "Caminho fora da raiz".
    @Test
    void caminhosSuspeitosRecusamOPacoteInteiro() {
        for (String ruim : new String[] {"../fora.json", "dashboards/../../etc/passwd", "/abs.json", "dashboards\\p2.json",
                "C:/x.json", "outra/pasta.json", "dashboards/sub/p2.json", "dashboards//p2.json"}) {
            Map<String, byte[]> m = basico();
            m.put(ruim, new byte[] {1});
            assertThat(codigo(zip(m), LIMITES)).as(ruim).isEqualTo(PackageException.PATH_INVALID);
        }
    }

    // Cenário "SVG recusado", no pacote.
    @Test
    void svgEmAssetsRecusaOPacote() {
        Map<String, byte[]> m = basico();
        m.put("manifest.json", MANIFESTO.replace("\"assets\": []", "\"assets\": [\"assets/logo.png\"]").getBytes(StandardCharsets.UTF_8));
        m.put("assets/logo.png", "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>x</script></svg>".getBytes(StandardCharsets.UTF_8));
        assertThat(codigo(zip(m), LIMITES)).isEqualTo(PackageException.TYPE_NOT_ALLOWED);
        // Fora do manifesto também.
        Map<String, byte[]> n = basico();
        n.put("assets/x.svg", "<svg/>".getBytes(StandardCharsets.UTF_8));
        assertThat(codigo(zip(n), LIMITES)).isEqualTo(PackageException.TYPE_NOT_ALLOWED);
    }

    @Test
    void limitesDeTamanhoEntradasECompressao() {
        byte[] z = zip(basico());
        assertThat(codigo(z, new PackageLimits(z.length - 1, 100, 50_000_000, 100))).isEqualTo(PackageException.TOO_LARGE);
        assertThat(codigo(z, new PackageLimits(10_000_000, 1, 50_000_000, 100))).isEqualTo(PackageException.TOO_MANY_ENTRIES);
        // Bomba: 5 MB de zeros comprimem para poucos KB.
        Map<String, byte[]> bomba = basico();
        bomba.put("dashboards/p1.json", ("{\"schemaVersion\": 1, \"x\": \"" + "0".repeat(5_000_000) + "\"}").getBytes(StandardCharsets.UTF_8));
        byte[] zb = zip(bomba);
        assertThat(codigo(zb, LIMITES)).isEqualTo(PackageException.COMPRESSION_RATIO);
        assertThat(codigo(zb, new PackageLimits(10_000_000, 100, 1_000_000, 100_000))).isEqualTo(PackageException.UNCOMPRESSED_TOO_LARGE);
    }

    // Cenário "Pacote mais novo".
    @Test
    void formatoMaisNovoInformaAVersaoDoEditor() {
        Map<String, byte[]> m = basico();
        m.put("manifest.json", MANIFESTO.replace("\"formatVersion\": 1", "\"formatVersion\": 2").replace("0.7.0", "2.0.0")
                .getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> PackageFormat.read(new ByteArrayInputStream(zip(m)), LIMITES))
                .isInstanceOfSatisfying(PackageException.class, e -> {
                    assertThat(e.code()).isEqualTo(PackageException.FORMAT_UNSUPPORTED);
                    assertThat(e.params()).containsEntry("supported", 1).containsEntry("editorVersion", "2.0.0");
                });
    }

    @Test
    void manifestoQueNaoBateComOsArquivos() {
        Map<String, byte[]> semArquivo = new LinkedHashMap<>();
        semArquivo.put("manifest.json", MANIFESTO.getBytes(StandardCharsets.UTF_8));
        assertThat(codigo(zip(semArquivo), LIMITES)).isEqualTo(PackageException.INVALID);
        Map<String, byte[]> sobra = basico();
        sobra.put("datasets/extra.json", "{}".getBytes(StandardCharsets.UTF_8));
        assertThat(codigo(zip(sobra), LIMITES)).isEqualTo(PackageException.INVALID);
        assertThat(codigo("não é zip".getBytes(StandardCharsets.UTF_8), LIMITES)).isEqualTo(PackageException.INVALID);
        Map<String, byte[]> semManifesto = new LinkedHashMap<>(basico());
        semManifesto.remove("manifest.json");
        assertThat(codigo(zip(semManifesto), LIMITES)).isEqualTo(PackageException.INVALID);
    }
}
