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
| `net.bytebuddy:byte-buddy` | 1.18.11 | Apache-2.0; embute ASM (BSD-3-Clause) | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.opentest4j:opentest4j` | 1.3.0 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.apiguardian:apiguardian-api` | 1.1.2 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.jspecify:jspecify` | 1.0.1 | Apache-2.0 | — | `LICENSE` de github.com/jspecify/jspecify, 2026-11-29 [confirmado] |
| `org.slf4j:slf4j-api` | 2.0.18 | MIT | — | `META-INF/LICENSE.txt` do jar, 2026-11-29 [confirmado] |
| `com.networknt:json-schema-validator` | 3.0.9 | Apache-2.0 | — | `LICENSE` de github.com/networknt/json-schema-validator, 2026-11-29 [confirmado]; só no teste de concordância (ADR-016) |
| `com.ethlo.time:itu` | 1.17.0 | Apache-2.0 | — | `LICENSE` de github.com/ethlo/itu, 2026-11-29 [confirmado] |
| `tools.jackson.dataformat:jackson-dataformat-yaml` | 3.1.5 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.snakeyaml:snakeyaml-engine` | 3.0.1 | Apache-2.0 | — | `LICENSE` de github.com/snakeyaml/snakeyaml-engine, 2026-11-29 [confirmado] |

### Ferramentas de build (não distribuídas, ADR-018)

| Ferramenta | Versão | Licença | Dependências fora de MIT, Apache e BSD | Conferido em |
| --- | --- | --- | --- | --- |
| `org.apache.maven.plugins:maven-compiler-plugin`, `maven-surefire-plugin`, `maven-enforcer-plugin`, `maven-jar-plugin` | 3.15.0, 3.6.1, 3.7.0, gerida pelo Maven | Apache-2.0 | — | [inferência: licença do projeto Apache Maven] |
| `org.codehaus.mojo:license-maven-plugin` | 2.10.0 | Apache-2.0 | — | [inferência: declarada no pom] |
| `org.jsonschema2pojo:jsonschema2pojo-maven-plugin` | 1.3.3 | Apache-2.0 | `com.sun.codemodel:codemodel` 2.6 e `javax.json.bind:javax.json.bind-api` 1.0 (CDDL-1.1, opção usada; ou GPL-2.0); `jakarta.json.bind:jakarta.json.bind-api` 2.0.0 (EPL-2.0, opção usada; ou GPL-2.0 com CPE) | `LICENSE` de github.com/joelittlejohn/jsonschema2pojo e poms das dependências, 2026-11-29 [confirmado] |
| `json-schema-to-typescript` (npm, em `schema/`) | 16.0.0 | MIT | `argparse` 2.0.1 (Python-2.0) | `LICENSE` de github.com/bcherny/json-schema-to-typescript e `package.json` das dependências, 2026-11-29 [confirmado]; árvore conferida no CI por `scripts/verificar-licencas-npm.mjs` |
| GitHub Actions `actions/checkout`, `actions/setup-java`, `actions/setup-node`, `actions/upload-artifact` | v7, v6, v7, v7 | MIT | — | LICENSE dos repositórios github.com/actions, 2026-11-29 [confirmado] |
| `@fission-ai/openspec` (CLI, via npx no CI) | 1.13.2 | MIT | — | LICENSE de github.com/Fission-AI/OpenSpec, 2026-11-29 [confirmado] |

## Dependências internas

| Dependência | Licença | Observação |
| --- | --- | --- |
| Archbase (`br.com.archbase:*`) | Própria da IntegrAllTech | Framework interno. Só em `archboard-archbase` (ADR-003), a partir da tarefa 3.6 |

## Frontend e Flutter

Entram com os pacotes `add-viewer-and-widgets` e `add-flutter-renderer`.
