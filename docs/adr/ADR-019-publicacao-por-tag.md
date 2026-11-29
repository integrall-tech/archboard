# ADR-019 — Publicação nos registros por tag de cada parte

- **Status:** Aceito
- **Data:** 2026-11-29
- **Decisor:** Edson Martins

## Contexto

O ADR-013 diz que o pipeline publica só a parte alterada, na `main`, e que as três partes (Java, web e Flutter) têm versão própria. O CI publicava os módulos Java no GitHub Packages a cada push na `main`, sem versão de release nem assinatura.

Os outros produtos da casa já publicam bibliotecas no Maven Central e no npm. O processo do reportlenz e do archflow [confirmado nos workflows do reportlenz]: release disparado por tag; versão tirada da tag; recusa de versão já publicada; testes antes de publicar, inclusive um hospedeiro de exemplo contra os artefatos; POM achatado; fontes, javadoc e assinatura GPG; ensaio no Central sem publicar; Maven 3.9 fixo, porque o 3.10 do runner corrompe o bundle do `central-publishing-maven-plugin`.

## Decisão

1. **Uma tag por parte**, criada na `main`: `java-v<semver>` publica os módulos Java; `react-v<semver>` e `flutter-v<semver>` entram com os pacotes 2 e 9. A versão publicada é a da tag.
2. **Java no Maven Central**, pelo Central Portal, com o groupId `tech.integrall.archboard`. O namespace `tech.integrall` é verificado na conta do Central pelo domínio `integrall.tech`. Publicados: `archboard-core`, `archboard-jpa`, `archboard-rest`, `archboard-spring-boot-starter` e `archboard-archbase`. O `archboard-parent` não é publicado: o POM sai achatado, sem `<parent>`, com as versões resolvidas.
3. **Pacote React no npm** como `@archbase/archboard-react`, o escopo dos outros produtos da casa.
4. O mesmo processo e os mesmos nomes de segredo do reportlenz: `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN`, `GPG_PRIVATE_KEY`, `MAVEN_GPG_PASSPHRASE`, `NPM_TOKEN`.
5. Antes da primeira publicação de uma parte, o workflow de ensaio valida o bundle no Central sem publicar.
6. Publicar é irreversível: o release recusa versão já publicada e roda os testes, inclusive a aplicação de exemplo contra os artefatos que vão subir.

## Consequências

- O GitHub Packages deixa de ser usado.
- O namespace `tech.integrall` precisa estar verificado antes da primeira tag `java-v*`; até lá, o ensaio acusa a recusa.
- Versões de Java, web e Flutter andam separadas; a compatibilidade entre elas é a do `schemaVersion` e da versão da API (ADR-013).

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Uma tag única `v*` para tudo, como no reportlenz | O ADR-013 dá versão própria a cada parte |
| Publicar como `br.com.archbase` | O groupId do projeto segue o domínio `integrall.tech` |
| GitHub Packages | Exige credencial até para baixar; os produtos da casa usam o Central |
