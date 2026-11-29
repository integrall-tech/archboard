# Dependências de terceiros

Registro exigido pelo ADR-010 e pelo ADR-017. Cada dependência entra aqui depois de conferido o arquivo LICENSE dela: no jar (`META-INF/LICENSE*`) ou, quando o jar não traz, no repositório de origem. O script `scripts/verificar-third-party.py` faz o pipeline falhar se o build usar uma dependência que não está nesta lista.

Colunas: **Exceção** é o número da exceção do ADR-017 (`—` quando a licença é MIT, Apache-2.0 ou BSD); **Conferido em** é a origem do LICENSE lido.

## Backend Java (`java/`)

### Produção

| Dependência | Versão | Licença | Exceção | Escopo | Módulos | Conferido em |
| --- | --- | --- | --- | --- | --- | --- |
| `tools.jackson.core:jackson-databind` | 3.1.5 | Apache-2.0 | — | compile | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `tools.jackson.core:jackson-core` | 3.1.5 | Apache-2.0 | — | compile (transitiva) | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | Apache-2.0 | — | compile (transitiva) | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `jakarta.persistence:jakarta.persistence-api` | 3.2.0 | EDL-1.0 (BSD-3-Clause), opção usada; ou EPL-2.0 | 1 | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.transaction:jakarta.transaction-api` | 2.0.1 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | compile (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.xml.bind:jakarta.xml.bind-api` | 4.0.5 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.activation:jakarta.activation-api` | 2.1.4 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.inject:jakarta.inject-api` | 2.0.1 | Apache-2.0 | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.hibernate.orm:hibernate-core` | 7.4.5.Final | Apache-2.0 | — | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.hibernate.models:hibernate-models` | 1.1.1 | Apache-2.0 | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.jboss.logging:jboss-logging` | 3.6.3.Final | Apache-2.0 | — | runtime (transitiva) | jpa | `LICENSE` de github.com/jboss-logging/jboss-logging, 2026-11-29 [confirmado] |
| `net.bytebuddy:byte-buddy` | 1.18.11 | Apache-2.0; embute ASM (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:jaxb-runtime` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:jaxb-core` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:txw2` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `com.sun.istack:istack-commons-runtime` | 4.1.2 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `LICENSE` de github.com/eclipse-ee4j/jaxb-istack-commons, 2026-11-29 [confirmado] |
| `org.eclipse.angus:angus-activation` | 2.0.3 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.antlr:antlr4-runtime` | 4.13.2 | BSD-3-Clause | — | runtime (transitiva) | jpa | `LICENSE.txt` de github.com/antlr/antlr4, 2026-11-29 [confirmado] |
| `org.flywaydb:flyway-core` | 12.4.0 | Apache-2.0 | — | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.flywaydb:flyway-database-postgresql` | 12.4.0 | Apache-2.0 | — | compile | jpa | `LICENSE` de github.com/flyway/flyway, 2026-11-29 [confirmado] |
| `com.zaxxer:HikariCP` | 7.0.2 | Apache-2.0 | — | compile | jpa | `LICENSE` de github.com/brettwooldridge/HikariCP, 2026-11-29 [confirmado]; pool das conexões de dataset |
| `org.springframework.boot:spring-boot` | 4.1.1 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework.boot:spring-boot-autoconfigure` | 4.1.1 | Apache-2.0 | — | compile | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-core` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-context` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-beans` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-aop` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-expression` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `commons-logging:commons-logging` | 1.3.6 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `io.micrometer:micrometer-observation` | 1.17.1 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `io.micrometer:micrometer-commons` | 1.17.1 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.jspecify:jspecify` | 1.0.1 | Apache-2.0 | — | compile (transitiva) | starter | `LICENSE` de github.com/jspecify/jspecify, 2026-11-29 [confirmado] |
| `org.springframework:spring-web` | 7.0.9 | Apache-2.0 | — | compile (transitiva) | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-webmvc` | 7.0.9 | Apache-2.0 | — | compile | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.servlet:jakarta.servlet-api` | 6.1.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | provided | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |

### Teste

| Dependência | Versão | Licença | Exceção | Conferido em |
| --- | --- | --- | --- | --- |
| `org.junit.jupiter:junit-jupiter` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.jupiter:junit-jupiter-api` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.jupiter:junit-jupiter-engine` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.jupiter:junit-jupiter-params` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.platform:junit-platform-launcher` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.platform:junit-platform-commons` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.junit.platform:junit-platform-engine` | 6.0.3 | EPL-2.0 | 2 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |
| `org.assertj:assertj-core` | 3.27.7 | Apache-2.0 | — | `LICENSE.txt` de github.com/assertj/assertj, 2026-11-29 [confirmado] |
| `com.tngtech.archunit:archunit` | 1.5.1 | Apache-2.0; embute ASM (BSD-3-Clause) e Guava (Apache-2.0) | — | `LICENSE` e `licenses/` de github.com/TNG/ArchUnit, 2026-11-29 [confirmado] |
| `com.tngtech.archunit:archunit-junit5` | 1.5.1 | Apache-2.0; embute ASM (BSD-3-Clause) e Guava (Apache-2.0) | — | `LICENSE` e `licenses/` de github.com/TNG/ArchUnit, 2026-11-29 [confirmado] |
| `com.tngtech.archunit:archunit-junit5-api` | 1.5.1 | Apache-2.0; embute ASM (BSD-3-Clause) e Guava (Apache-2.0) | — | `LICENSE` e `licenses/` de github.com/TNG/ArchUnit, 2026-11-29 [confirmado] |
| `com.tngtech.archunit:archunit-junit5-engine` | 1.5.1 | Apache-2.0; embute ASM (BSD-3-Clause) e Guava (Apache-2.0) | — | `LICENSE` e `licenses/` de github.com/TNG/ArchUnit, 2026-11-29 [confirmado] |
| `com.tngtech.archunit:archunit-junit5-engine-api` | 1.5.1 | Apache-2.0; embute ASM (BSD-3-Clause) e Guava (Apache-2.0) | — | `LICENSE` e `licenses/` de github.com/TNG/ArchUnit, 2026-11-29 [confirmado] |
| `org.opentest4j:opentest4j` | 1.3.0 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.apiguardian:apiguardian-api` | 1.1.2 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.slf4j:slf4j-api` | 2.0.18 | MIT | — | `META-INF/LICENSE.txt` do jar, 2026-11-29 [confirmado] |
| `com.networknt:json-schema-validator` | 3.0.9 | Apache-2.0 | — | `LICENSE` de github.com/networknt/json-schema-validator, 2026-11-29 [confirmado]; só no teste de concordância (ADR-016) |
| `com.ethlo.time:itu` | 1.17.0 | Apache-2.0 | — | `LICENSE` de github.com/ethlo/itu, 2026-11-29 [confirmado] |
| `tools.jackson.dataformat:jackson-dataformat-yaml` | 3.1.5 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.snakeyaml:snakeyaml-engine` | 3.0.1 | Apache-2.0 | — | `LICENSE` de github.com/snakeyaml/snakeyaml-engine, 2026-11-29 [confirmado] |
| `org.postgresql:postgresql` | 42.7.13 | BSD-2-Clause; embute scram e stringprep (BSD-2-Clause) | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.checkerframework:checker-qual` | 3.55.1 | MIT | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.testcontainers:testcontainers` | 2.0.5 | MIT | — | `LICENSE` de github.com/testcontainers/testcontainers-java, 2026-11-29 [confirmado] |
| `org.testcontainers:testcontainers-database-commons` | 2.0.5 | MIT | — | `LICENSE` de github.com/testcontainers/testcontainers-java, 2026-11-29 [confirmado] |
| `org.testcontainers:testcontainers-jdbc` | 2.0.5 | MIT | — | `LICENSE` de github.com/testcontainers/testcontainers-java, 2026-11-29 [confirmado] |
| `org.testcontainers:testcontainers-junit-jupiter` | 2.0.5 | MIT | — | `LICENSE` de github.com/testcontainers/testcontainers-java, 2026-11-29 [confirmado] |
| `org.testcontainers:testcontainers-postgresql` | 2.0.5 | MIT | — | `LICENSE` de github.com/testcontainers/testcontainers-java, 2026-11-29 [confirmado] |
| `com.github.docker-java:docker-java-api` | 3.7.1 | Apache-2.0 | — | `LICENSE` de github.com/docker-java/docker-java, 2026-11-29 [confirmado] |
| `com.github.docker-java:docker-java-transport` | 3.7.1 | Apache-2.0 | — | `LICENSE` de github.com/docker-java/docker-java, 2026-11-29 [confirmado] |
| `com.github.docker-java:docker-java-transport-zerodep` | 3.7.1 | Apache-2.0 | — | `LICENSE` de github.com/docker-java/docker-java, 2026-11-29 [confirmado] |
| `net.java.dev.jna:jna` | 5.18.1 | Apache-2.0, opção usada; ou LGPL-2.1-or-later | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.apache.commons:commons-compress` | 1.28.0 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.apache.commons:commons-lang3` | 3.20.0 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `commons-codec:commons-codec` | 1.21.0 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `commons-io:commons-io` | 2.20.0 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.rnorth.duct-tape:duct-tape` | 1.0.8 | MIT | — | `LICENSE` de github.com/rnorth/duct-tape, 2026-11-29 [confirmado] |
| `org.jetbrains:annotations` | 17.0.0 | Apache-2.0 | — | `LICENSE` de github.com/JetBrains/java-annotations, 2026-11-29 [confirmado] |
| `org.springframework.boot:spring-boot-test` | 4.1.1 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-test` | 7.0.9 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.hamcrest:hamcrest` | 3.0 | BSD-3-Clause | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `com.jayway.jsonpath:json-path` | 2.10.0 | Apache-2.0 | — | `LICENSE` de github.com/json-path/JsonPath, 2026-11-29 [confirmado] |
| `net.minidev:json-smart` | 2.6.0 | Apache-2.0 | — | `LICENSE` de github.com/netplex/json-smart-v2, 2026-11-29 [confirmado] |
| `net.minidev:accessors-smart` | 2.6.0 | Apache-2.0 | — | `LICENSE` de github.com/netplex/json-smart-v2, 2026-11-29 [confirmado] |
| `org.ow2.asm:asm` | 9.7.1 | BSD-3-Clause | — | pom (BSD-3-Clause) e licença do projeto em asm.ow2.io/license.html, 2026-11-29 [confirmado no pom] |

### Ferramentas de build (não distribuídas, ADR-018)

| Ferramenta | Versão | Licença | Dependências fora de MIT, Apache e BSD | Conferido em |
| --- | --- | --- | --- | --- |
| `org.apache.maven.plugins:maven-compiler-plugin`, `maven-surefire-plugin`, `maven-enforcer-plugin`, `maven-jar-plugin` | 3.15.0, 3.6.1, 3.7.0, gerida pelo Maven | Apache-2.0 | — | [inferência: licença do projeto Apache Maven] |
| `org.codehaus.mojo:license-maven-plugin` | 2.10.0 | Apache-2.0 | — | [inferência: declarada no pom] |
| `org.jsonschema2pojo:jsonschema2pojo-maven-plugin` | 1.3.3 | Apache-2.0 | `com.sun.codemodel:codemodel` 2.6 e `javax.json.bind:javax.json.bind-api` 1.0 (CDDL-1.1, opção usada; ou GPL-2.0); `jakarta.json.bind:jakarta.json.bind-api` 2.0.0 (EPL-2.0, opção usada; ou GPL-2.0 com CPE) | `LICENSE` de github.com/joelittlejohn/jsonschema2pojo e poms das dependências, 2026-11-29 [confirmado] |
| `json-schema-to-typescript` (npm, em `schema/`) | 16.0.0 | MIT | `argparse` 2.0.1 (Python-2.0) | `LICENSE` de github.com/bcherny/json-schema-to-typescript e `package.json` das dependências, 2026-11-29 [confirmado]; árvore conferida no CI por `scripts/verificar-licencas-npm.mjs` |
| Publicação no Central (perfil `maven-central`, ADR-019): `maven-source-plugin`, `maven-javadoc-plugin`, `maven-gpg-plugin` (Apache Maven), `flatten-maven-plugin`, `versions-maven-plugin` (MojoHaus), `central-publishing-maven-plugin` (Sonatype) | 3.3.0, 3.6.3, 3.2.7, 1.6.0, a do Maven, 0.10.0 | Apache-2.0 | — | poms dos plugins, 2026-11-29 [confirmado no pom] |
| GitHub Actions `stCarolas/setup-maven`, `softprops/action-gh-release` | v5, v2 | MIT | — | LICENSE dos repositórios, 2026-11-29 [confirmado] |
| GitHub Actions `actions/checkout`, `actions/setup-java`, `actions/setup-node`, `actions/upload-artifact` | v7, v6, v7, v7 | MIT | — | LICENSE dos repositórios github.com/actions, 2026-11-29 [confirmado] |
| `@fission-ai/openspec` (CLI, via npx no CI) | 1.13.2 | MIT | — | LICENSE de github.com/Fission-AI/OpenSpec, 2026-11-29 [confirmado] |

### Aplicação de exemplo (`examples/`, não distribuída)

O exemplo usa o Spring Boot como um hospedeiro usaria. Fora das dependências já listadas acima (todas MIT, Apache-2.0, BSD ou EDL-1.0), só estas pedem exceção:

| Dependência | Versão | Licença | Exceção | Conferido em |
| --- | --- | --- | --- | --- |
| `ch.qos.logback:logback-classic` | 1.5.38 | EPL-2.0, opção usada; ou LGPL-2.1 | 3 | `LICENSE.txt` de github.com/qos-ch/logback, 2026-11-29 [confirmado] |
| `ch.qos.logback:logback-core` | 1.5.38 | EPL-2.0, opção usada; ou LGPL-2.1 | 3 | `LICENSE.txt` de github.com/qos-ch/logback, 2026-11-29 [confirmado] |
| `jakarta.annotation:jakarta.annotation-api` | 3.0.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | `META-INF/LICENSE.md` do jar, 2026-11-29 [confirmado] |

## Dependências internas

| Dependência | Licença | Observação |
| --- | --- | --- |
| `br.com.archbase:archbase-domain-driven-design-spec` 3.4.4 | Própria da IntegrAllTech (o pom declara Apache-2.0) | Framework interno. Só em `archboard-archbase`, escopo `provided`: contexto de tenant |
| `br.com.archbase:archbase-security` 3.4.4 | Própria da IntegrAllTech (o pom declara Apache-2.0) | Framework interno. Só em `archboard-archbase`, escopo `provided`: usuário, permissões, trilha de segurança |

A árvore transitiva do Archbase chega como `provided` e é do hospedeiro: o ArchBoard não a distribui e a auditoria de licenças a deixa de fora (`licencas.escopos.excluidos` no módulo).

## Frontend e Flutter

Entram com os pacotes `add-viewer-and-widgets` e `add-flutter-renderer`.
