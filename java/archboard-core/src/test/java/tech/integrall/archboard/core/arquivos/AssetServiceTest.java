package tech.integrall.archboard.core.arquivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tech.integrall.archboard.core.auditoria.AuditEventTypes;
import tech.integrall.archboard.core.auditoria.RecordingAuditSink;
import tech.integrall.archboard.core.configuracao.DefaultSettingsProvider;
import tech.integrall.archboard.core.configuracao.InMemoryTenantSettingStore;
import tech.integrall.archboard.core.configuracao.InstallationSettings;
import tech.integrall.archboard.core.configuracao.TenantSettings;
import tech.integrall.archboard.core.erro.NotFoundException;
import tech.integrall.archboard.core.erro.PermissionDeniedException;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.permissao.RolePermissionEvaluator;
import tech.integrall.archboard.core.permissao.Roles;

/** Repositório de arquivos do tenant (add-templates-packages-server, A.1; RFC-003, seção 4). */
class AssetServiceTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    static final byte[] SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8);

    final Clock relogio = Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC);
    final RecordingAuditSink auditoria = new RecordingAuditSink();
    final RolePermissionEvaluator permissoes = new RolePermissionEvaluator();
    final InMemoryAssetStore loja = new InMemoryAssetStore();

    AssetService servico(String maxSize) {
        InstallationSettings inst = InstallationSettings.from(Map.of("settings.cache-ttl", "0s", "assets.max-size", maxSize));
        TenantSettings cfg = new TenantSettings(new DefaultSettingsProvider(new InMemoryTenantSettingStore(), inst, relogio), inst,
                permissoes, auditoria, relogio, List.of());
        return new AssetService(loja, permissoes, cfg, auditoria, relogio);
    }

    final Scope autor = new Scope("t1", "ana", Set.of(Roles.DASH_AUTHOR), Map.of());
    final Scope leitor = new Scope("t1", "caio", Set.of(Roles.DASH_VIEWER), Map.of());
    final Scope outroTenant = new Scope("t2", "bia", Set.of(Roles.DASH_AUTHOR), Map.of());

    @Test
    void autorEnviaLeitorLeEOutroTenantNaoVe() {
        AssetService s = servico("5MB");
        StoredAsset a = s.upload(autor, "C:\\fotos\\../logo da empresa.png", PNG);
        assertThat(a.mediaType()).isEqualTo(AssetTypes.PNG);
        assertThat(a.name()).isEqualTo("logo da empresa.png");
        assertThat(a.size()).isEqualTo(PNG.length);
        assertThat(s.content(leitor, a.id())).isEqualTo(PNG);
        assertThat(s.list(leitor)).extracting(StoredAsset::id).containsExactly(a.id());
        assertThatThrownBy(() -> s.content(outroTenant, a.id())).isInstanceOf(NotFoundException.class);
        assertThat(auditoria.events()).filteredOn(e -> e.type().equals(AuditEventTypes.ASSET_UPLOADED)).singleElement()
                .satisfies(e -> assertThat(e.details()).containsEntry("mediaType", "image/png").containsKey("sha256"));
    }

    // Spec packaging, cenário "SVG recusado"; também o SVG com extensão de imagem.
    @Test
    void svgEDesconhecidoSaoRecusadosPeloConteudo() {
        AssetService s = servico("5MB");
        assertThatThrownBy(() -> s.upload(autor, "logo.svg", SVG)).isInstanceOfSatisfying(AssetException.class,
                e -> assertThat(e.code()).isEqualTo(AssetException.TYPE_NOT_ALLOWED));
        assertThatThrownBy(() -> s.upload(autor, "logo.png", SVG)).isInstanceOfSatisfying(AssetException.class,
                e -> assertThat(e.code()).isEqualTo(AssetException.TYPE_NOT_ALLOWED));
        assertThatThrownBy(() -> s.upload(autor, "x.png", new byte[0])).isInstanceOfSatisfying(AssetException.class,
                e -> assertThat(e.code()).isEqualTo(AssetException.INVALID));
        assertThat(loja.list("t1")).isEmpty();
    }

    @Test
    void acimaDoTamanhoMaximo() {
        AssetService s = servico("10B");
        assertThatThrownBy(() -> s.upload(autor, "logo.png", PNG)).isInstanceOfSatisfying(AssetException.class,
                e -> assertThat(e.code()).isEqualTo(AssetException.TOO_LARGE));
    }

    @Test
    void fluxoGrandeDemaisNaoELidoInteiro() {
        AssetService s = servico("10B");
        java.io.ByteArrayInputStream grande = new java.io.ByteArrayInputStream(new byte[1_000_000]);
        assertThatThrownBy(() -> s.upload(autor, "logo.png", grande)).isInstanceOfSatisfying(AssetException.class,
                e -> assertThat(e.code()).isEqualTo(AssetException.TOO_LARGE));
        assertThat(grande.available()).as("parou no limite mais um").isEqualTo(1_000_000 - 11);
        assertThat(servico("5MB").upload(autor, "logo.png", new java.io.ByteArrayInputStream(PNG)).size()).isEqualTo(PNG.length);
    }

    // Telão por link: escopo sem papéis, só os arquivos que a publicação mostra.
    @Test
    void telaoSoLeOQueAPublicacaoReferencia() {
        AssetService s = servico("5MB");
        StoredAsset logo = s.upload(autor, "logo.png", PNG);
        StoredAsset outro = s.upload(autor, "outro.png", PNG);
        String doc = "{\"widgets\": [{\"id\": \"w1\", \"type\": \"image\", \"props\": {\"asset\": \"" + logo.id() + "\"}},"
                + " {\"id\": \"w2\", \"type\": \"rich-text\", \"props\": {\"asset\": \"" + outro.id() + "\"}}]}";
        Scope link = new Scope("t1", "display:l1", Set.of(), Map.of());
        assertThat(s.contentForDisplay(link, doc, logo.id())).isEqualTo(PNG);
        assertThatThrownBy(() -> s.contentForDisplay(link, doc, outro.id())).isInstanceOf(NotFoundException.class);
        Scope linkDeOutroTenant = new Scope("t2", "display:l2", Set.of(), Map.of());
        assertThatThrownBy(() -> s.contentForDisplay(linkDeOutroTenant, doc, logo.id())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void soQuemEditaEnviaEApaga() {
        AssetService s = servico("5MB");
        assertThatThrownBy(() -> s.upload(leitor, "logo.png", PNG)).isInstanceOf(PermissionDeniedException.class);
        StoredAsset a = s.upload(autor, "logo.png", PNG);
        assertThatThrownBy(() -> s.delete(leitor, a.id())).isInstanceOf(PermissionDeniedException.class);
        s.delete(autor, a.id());
        assertThatThrownBy(() -> s.delete(autor, a.id())).isInstanceOf(NotFoundException.class);
        Scope semPapel = new Scope("t1", "zé", Set.of(), Map.of());
        assertThatThrownBy(() -> s.list(semPapel)).isInstanceOf(PermissionDeniedException.class);
    }
}
