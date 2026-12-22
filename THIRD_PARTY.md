# Dependências de terceiros

Registro exigido pelo ADR-010 e pelo ADR-017. Cada dependência entra aqui depois de conferido o arquivo LICENSE dela: no jar (`META-INF/LICENSE*`) ou, quando o jar não traz, no repositório de origem. O script `scripts/verificar-third-party.py` faz o pipeline falhar se o build usar uma dependência que não está nesta lista.

Colunas: **Exceção** é o número da exceção do ADR-017 (`—` quando a licença é MIT, Apache-2.0 ou BSD); **Conferido em** é a origem do LICENSE lido.

## Backend Java (`java/`)

### Produção

| Dependência | Versão | Licença | Exceção | Escopo | Módulos | Conferido em |
| --- | --- | --- | --- | --- | --- | --- |
| `tools.jackson.core:jackson-databind` | 3.1.7 | Apache-2.0 | — | compile | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `tools.jackson.core:jackson-core` | 3.1.7 | Apache-2.0 | — | compile (transitiva) | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | Apache-2.0 | — | compile (transitiva) | core | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `jakarta.persistence:jakarta.persistence-api` | 3.2.0 | EDL-1.0 (BSD-3-Clause), opção usada; ou EPL-2.0 | 1 | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.transaction:jakarta.transaction-api` | 2.0.1 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | compile (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.xml.bind:jakarta.xml.bind-api` | 4.0.5 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.activation:jakarta.activation-api` | 2.1.4 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.inject:jakarta.inject-api` | 2.0.1 | Apache-2.0 | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.hibernate.orm:hibernate-core` | 7.4.13.Final | Apache-2.0 | — | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.hibernate.models:hibernate-models` | 1.1.2 | Apache-2.0 | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.jboss.logging:jboss-logging` | 3.6.3.Final | Apache-2.0 | — | runtime (transitiva) | jpa | `LICENSE` de github.com/jboss-logging/jboss-logging, 2026-11-29 [confirmado] |
| `net.bytebuddy:byte-buddy` | 1.18.15 | Apache-2.0; embute ASM (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:jaxb-runtime` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:jaxb-core` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.glassfish.jaxb:txw2` | 4.0.9 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `com.sun.istack:istack-commons-runtime` | 4.1.2 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `LICENSE` de github.com/eclipse-ee4j/jaxb-istack-commons, 2026-11-29 [confirmado] |
| `org.eclipse.angus:angus-activation` | 2.0.3 | EDL-1.0 (BSD-3-Clause) | — | runtime (transitiva) | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.antlr:antlr4-runtime` | 4.13.2 | BSD-3-Clause | — | runtime (transitiva) | jpa | `LICENSE.txt` de github.com/antlr/antlr4, 2026-11-29 [confirmado] |
| `org.flywaydb:flyway-core` | 12.4.0 | Apache-2.0 | — | compile | jpa | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.flywaydb:flyway-database-postgresql` | 12.4.0 | Apache-2.0 | — | compile | jpa | `LICENSE` de github.com/flyway/flyway, 2026-11-29 [confirmado] |
| `com.zaxxer:HikariCP` | 7.0.2 | Apache-2.0 | — | compile | jpa | `LICENSE` de github.com/brettwooldridge/HikariCP, 2026-11-29 [confirmado]; pool das conexões de dataset |
| `org.springframework.boot:spring-boot` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework.boot:spring-boot-autoconfigure` | 4.1.2 | Apache-2.0 | — | compile | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-core` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-context` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-beans` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-aop` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-expression` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `commons-logging:commons-logging` | 1.3.6 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `io.micrometer:micrometer-observation` | 1.17.2 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `io.micrometer:micrometer-commons` | 1.17.2 | Apache-2.0 | — | compile (transitiva) | starter | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.jspecify:jspecify` | 1.0.1 | Apache-2.0 | — | compile (transitiva) | starter | `LICENSE` de github.com/jspecify/jspecify, 2026-11-29 [confirmado] |
| `org.springframework:spring-web` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-webmvc` | 7.0.10 | Apache-2.0 | — | compile | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `jakarta.servlet:jakarta.servlet-api` | 6.1.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | provided | rest | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `com.hivemq:hivemq-mqtt-client` | 1.4.2 | Apache-2.0 | — | compile | mqtt | `LICENSE` de github.com/hivemq/hivemq-mqtt-client, 2026-12-02 [confirmado]; cliente MQTT (ADR-025) |
| `io.reactivex.rxjava2:rxjava` | 2.2.21 | Apache-2.0 | — | compile (transitiva) | mqtt | `LICENSE` de github.com/ReactiveX/RxJava (branch 2.x), 2026-12-02 [confirmado] |
| `org.reactivestreams:reactive-streams` | 1.0.4 | MIT-0 (família MIT, adendo ao ADR-017) | — | compile (transitiva) | mqtt | `LICENSE` de github.com/reactive-streams/reactive-streams-jvm na tag v1.0.4, 2026-12-02 [confirmado] |
| `org.jetbrains:annotations` | 26.1.0 | Apache-2.0 | — | compile (transitiva) | mqtt | `LICENSE.txt` de github.com/JetBrains/java-annotations, 2026-12-02 [confirmado] |
| `org.jctools:jctools-core` | 4.0.7 | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE` de github.com/JCTools/JCTools, 2026-12-02 [confirmado] |
| `com.google.dagger:dagger` | 2.42 | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/google/dagger, 2026-12-02 [confirmado] |
| `javax.inject:javax.inject` | 1 | Apache-2.0 | — | runtime (transitiva) | mqtt | cabeçalho de licença dos fontes (`javax.inject-1-sources.jar`) e POM, 2026-12-02 [confirmado] |
| `io.netty:netty-buffer` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-codec` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-codec-base` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-codec-compression` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-codec-marshalling` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-codec-protobuf` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-common` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-handler` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-resolver` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-transport` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |
| `io.netty:netty-transport-native-unix-common` | 4.2.19.Final | Apache-2.0 | — | runtime (transitiva) | mqtt | `LICENSE.txt` de github.com/netty/netty (branch 4.2), 2026-12-02 [confirmado]; versão do Spring Boot |

### Modo serviço (`archboard-server`, distribuído na imagem Docker, ADR-027)

Além das dependências da biblioteca, listadas acima. O servidor usa Log4j 2 no lugar do Logback (ADR-017) e Jetty no lugar do Tomcat (ADR-030; versões de 05/12/2026 pelo BOM do Spring Boot 4.1.2, sem mudança de licença nas que só subiram de versão). O JRE da imagem é exceção de plataforma (ADR-017, adendo de 04/12/2026).

| Dependência | Versão | Licença | Exceção | Escopo | Módulos | Conferido em |
| --- | --- | --- | --- | --- | --- | --- |
| `com.nimbusds:nimbus-jose-jwt` | 10.9.1 | Apache-2.0; embute Gson e JCIP Annotations (Apache-2.0) | — | compile (transitiva) | server | `<licenses>` do POM (Apache-2.0); o jar não traz LICENSE, e os pacotes embutidos estão em `com/nimbusds/jose/shaded/{gson,jcip}`, 2026-12-04 [confirmado no POM; licença dos embutidos: inferência] |
| `org.apache.logging.log4j:log4j-api` | 2.25.5 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.apache.logging.log4j:log4j-core` | 2.25.5 | Apache-2.0 | — | runtime | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.apache.logging.log4j:log4j-jul` | 2.25.5 | Apache-2.0 | — | runtime | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.apache.logging.log4j:log4j-slf4j2-impl` | 2.25.5 | Apache-2.0 | — | runtime | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.eclipse.jetty:jetty-alpn-client` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-annotations` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-client` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-http` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-io` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-plus` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-security` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-session` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-util` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.compression:jetty-compression-common` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.compression:jetty-compression-gzip` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.compression:jetty-compression-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | runtime (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee:jetty-ee-webapp` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11:jetty-ee11-annotations` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11:jetty-ee11-plus` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11:jetty-ee11-servlet` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11:jetty-ee11-webapp` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-jakarta-client` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-jakarta-common` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-jakarta-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-jetty-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.ee11.websocket:jetty-ee11-websocket-servlet` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-core-client` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-core-common` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-core-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-jetty-api` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-jetty-common` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty.websocket:jetty-websocket-jetty-server` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0 | — | compile (transitiva) | server | `<licenses>` do POM `jetty-project` (EPL-2.0 e Apache-2.0); o jar não traz LICENSE, 2026-12-05 [confirmado no POM] |
| `org.eclipse.jetty:jetty-xml` | 12.1.14 | Apache-2.0, opção usada; ou EPL-2.0; embute três esquemas públicos do W3C (`xml.xsd`, `XMLSchema.dtd`, `datatypes.dtd`) | 4 | compile (transitiva) | server | `<licenses>` do POM `jetty-project`; listagem do jar, 2026-12-05 [confirmado no POM; licença dos esquemas do W3C: inferência] |
| `org.springframework.boot:spring-boot-jetty` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-05 [confirmado] |
| `org.springframework.boot:spring-boot-starter-jetty` | 4.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE*` do jar, 2026-12-05 [confirmado] |
| `org.springframework.boot:spring-boot-starter-jetty-runtime` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-05 [confirmado] |
| `jakarta.websocket:jakarta.websocket-api` | 2.2.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | compile (transitiva) | server | `META-INF/LICENSE.md` do jar, 2026-12-05 [confirmado] |
| `jakarta.websocket:jakarta.websocket-client-api` | 2.2.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | compile (transitiva) | server | `META-INF/LICENSE.md` do jar, 2026-12-05 [confirmado] |
| `jakarta.interceptor:jakarta.interceptor-api` | 2.2.0 | EPL-2.0, opção usada; ou GPL-2.0 com CPE | 1 | compile (transitiva) | server | `META-INF/LICENSE.md` do jar, 2026-12-05 [confirmado] |
| `jakarta.enterprise:jakarta.enterprise.cdi-api` | 4.1.0 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-05 [confirmado] |
| `jakarta.enterprise:jakarta.enterprise.lang-model` | 4.1.0 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-05 [confirmado] |
| `org.ow2.asm:asm-commons` | 9.10.1 | BSD-3-Clause | — | compile (transitiva) | server | `<licenses>` do POM (BSD-3-Clause), 2026-12-05 [confirmado no POM] |
| `org.ow2.asm:asm-tree` | 9.10.1 | BSD-3-Clause | — | compile (transitiva) | server | `<licenses>` do POM (BSD-3-Clause), 2026-12-05 [confirmado no POM] |
| `org.apache.tomcat.embed:tomcat-embed-el` | 11.0.27 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-http-converter` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-jackson` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-jdbc` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-persistence` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-servlet` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-sql` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-jackson` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-jdbc` | 4.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-log4j2` | 4.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-webmvc` | 4.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-transaction` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-web-server` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-webmvc` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.security:spring-security-core` | 7.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.security:spring-security-crypto` | 7.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.security:spring-security-oauth2-core` | 7.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework.security:spring-security-oauth2-jose` | 7.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework:spring-jdbc` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.springframework:spring-tx` | 7.0.10 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE*` do jar, 2026-12-04 [confirmado] |
| `org.yaml:snakeyaml` | 2.6 | Apache-2.0 | — | compile (transitiva) | server | `<licenses>` do POM (Apache-2.0); o jar não traz LICENSE, 2026-12-04 [confirmado no POM] |
| `io.micrometer:micrometer-core` | 1.17.2 | Apache-2.0; embute trechos do Netty, do Commons Lang, do Moshi e do Spring (Apache-2.0) | — | compile (transitiva) | server | `META-INF/LICENSE` e `META-INF/NOTICE` do jar, 2026-12-04 [confirmado] |
| `io.micrometer:micrometer-jakarta9` | 1.17.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE` do jar, 2026-12-04 [confirmado] |
| `org.hdrhistogram:HdrHistogram` | 2.2.2 | BSD-2-Clause, opção usada; ou domínio público (CC0) | — | runtime (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-actuator` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-actuator-autoconfigure` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-health` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-micrometer-metrics` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-micrometer-observation` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-actuator` | 4.1.2 | Apache-2.0 | — | compile | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |
| `org.springframework.boot:spring-boot-starter-micrometer-metrics` | 4.1.2 | Apache-2.0 | — | compile (transitiva) | server | `META-INF/LICENSE.txt` do jar, 2026-12-04 [confirmado] |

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
| `org.slf4j:slf4j-api` | 2.0.20 | MIT | — | `META-INF/LICENSE.txt` do jar, 2026-11-29 [confirmado] |
| `com.networknt:json-schema-validator` | 3.0.9 | Apache-2.0 | — | `LICENSE` de github.com/networknt/json-schema-validator, 2026-11-29 [confirmado]; só no teste de concordância (ADR-016) |
| `com.ethlo.time:itu` | 1.17.0 | Apache-2.0 | — | `LICENSE` de github.com/ethlo/itu, 2026-11-29 [confirmado] |
| `tools.jackson.dataformat:jackson-dataformat-yaml` | 3.1.7 | Apache-2.0 | — | `META-INF/LICENSE` do jar, 2026-11-29 [confirmado] |
| `org.snakeyaml:snakeyaml-engine` | 3.0.1 | Apache-2.0 | — | `LICENSE` de github.com/snakeyaml/snakeyaml-engine, 2026-11-29 [confirmado] |
| `org.postgresql:postgresql` | 42.7.14 | BSD-2-Clause; embute scram e stringprep (BSD-2-Clause) | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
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
| `org.springframework.boot:spring-boot-test` | 4.1.2 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
| `org.springframework:spring-test` | 7.0.10 | Apache-2.0 | — | `META-INF/LICENSE*` do jar, 2026-11-29 [confirmado] |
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
| GitHub Actions `subosito/flutter-action`, `dart-lang/setup-dart` | v2, v1 | MIT, BSD-3-Clause | — | LICENSE dos repositórios, 2026-12-07 [confirmado] |
| `@fission-ai/openspec` (CLI, via npx no CI) | 1.13.2 | MIT | — | LICENSE de github.com/Fission-AI/OpenSpec, 2026-11-29 [confirmado] |

### Requisitos de instalação (não distribuídos, ADR-031)

Programas que o hospedeiro instala e o ArchBoard só chama, como o banco. Nenhum é baixado em tempo de execução nem vai em artefato publicado; por isso ficam fora do ADR-017.

| Programa | Quem usa | Licença | Observação |
| --- | --- | --- | --- |
| Chromium (sem tela) | `archboard-render`, implementação padrão do `DashboardRenderer`, pelo caminho em `render.chromium-path` | BSD-3-Clause no código do Chromium, com componentes de terceiros sob outras licenças [inferência: arquivo `LICENSE` e `about:credits` do projeto Chromium] | O hospedeiro escolhe e instala a distribuição (pacote do sistema, imagem). No CI, o teste do módulo usa o Google Chrome que já vem no runner do GitHub (`ARCHBOARD_CHROMIUM`), só para teste. |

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
| `br.com.archbase:archbase-domain-driven-design-spec` 4.1.1 | Própria da IntegrAllTech (o pom declara Apache-2.0) | Framework interno. Só em `archboard-archbase`, escopo `provided`: contexto de tenant |
| `br.com.archbase:archbase-security` 4.1.1 | Própria da IntegrAllTech (o pom declara Apache-2.0) | Framework interno. Só em `archboard-archbase`, escopo `provided`: usuário, permissões, trilha de segurança |

A árvore transitiva do Archbase chega como `provided` e é do hospedeiro: o ArchBoard não a distribui e a auditoria de licenças a deixa de fora (`licencas.escopos.excluidos` no módulo).

## Frontend React (`web/archboard-react`)

A árvore é conferida no CI por `scripts/verificar-licencas-npm.mjs`: em `--producao`, o que chega ao hospedeiro (dependências e dependências de par, com as transitivas) só pode ser MIT, ISC (adendo ao ADR-017), Apache-2.0 ou BSD e precisa do arquivo de licença no pacote; o resto da árvore segue as listas do ADR-017 e do ADR-018. Pacote sem arquivo de licença no tarball só passa com o LICENSE conferido na origem e registrado em `scripts/licencas-npm-conferidas.json`, na versão exata.

### Produção

| Dependência | Versão | Licença | Tipo | Conferido em |
| --- | --- | --- | --- | --- |
| `react`, `react-dom` | 19.3.1 | MIT | par | `LICENSE` do pacote, 2026-11-29 [confirmado] |
| `@mantine/core`, `@mantine/hooks` | 9.8.3 | MIT | par | `LICENSE` do pacote, 2026-11-29 [confirmado] |
| `react-grid-layout` | 2.3.0 | MIT | dependência | `LICENSE` do pacote, 2026-11-29 [confirmado] |
| Transitivas da grade: `react-draggable` 4.7.2, `react-resizable` 3.2.0, `clsx` 2.1.1, `fast-equals` 4.0.3, `prop-types` 15.8.1, `react-is` 17.0.2, `resize-observer-polyfill` 1.5.1, `loose-envify` 1.4.0, `js-tokens` 4.0.0, `object-assign` 4.1.1 | — | MIT | transitiva | `LICENSE` de cada pacote, 2026-11-29 [confirmado] |
| Transitivas do Mantine: `@floating-ui/*`, `tabbable` 6.5.2, `react-number-format` 5.4.5, `react-remove-scroll` 2.7.2, `react-style-singleton` 2.2.3, `use-callback-ref` 1.3.3, `use-sidecar` 1.1.3, `get-nonce` 1.0.1, `detect-node-es` 1.1.0, `tagged-tag` 1.0.0, `scheduler` 0.28.0 | — | MIT | transitiva (do par) | `LICENSE` de cada pacote, 2026-11-29 [confirmado] |
| `react-remove-scroll-bar` | 2.3.8 | MIT | transitiva (do par) | o tarball não traz LICENSE; conferido em github.com/theKashey/react-remove-scroll-bar/blob/master/LICENSE, 2026-11-29 [confirmado] |
| `type-fest` | 5.10.0 | MIT OR CC0-1.0, usado pela MIT | transitiva (do par) | `license` do pacote, 2026-11-29 [confirmado] |
| `tslib` | 2.9.1 | 0BSD | transitiva (do par) | `LICENSE.txt` do pacote, 2026-11-29 [confirmado] |
| `echarts` | 6.1.0 | Apache-2.0 | dependência (ADR-020) | `LICENSE` e `NOTICE` do pacote, 2026-11-30 [confirmado]. Traz trechos do D3 sob a licença BSD-3-Clause de `licenses/LICENSE-d3` |
| `html-to-image` | 1.11.13 | MIT | dependência (ADR-010), sem dependências próprias | `LICENSE` do pacote, 2026-12-01 [confirmado] |
| `zrender` | 6.1.0 | BSD-3-Clause | transitiva (do ECharts) | `LICENSE` do pacote, 2026-11-30 [confirmado] |
| `tslib` | 2.3.0 | 0BSD | transitiva (do ECharts e do zrender) | `LICENSE.txt` do pacote, 2026-11-30 [confirmado] |
| `@tanstack/react-table`, `@tanstack/table-core` | 9.3.1 | MIT | dependência (ADR-020) | `LICENSE` dos pacotes, 2026-11-30 [confirmado] |
| `@tanstack/react-store`, `@tanstack/store` | 0.11.4, 0.11.3 | MIT | transitiva (da TanStack Table) | `LICENSE` dos pacotes, 2026-11-30 [confirmado] |
| `use-sync-external-store` | 1.7.0 | MIT | transitiva (do `@tanstack/react-store`) | `LICENSE` do pacote, 2026-11-30 [confirmado] |
| `@xyflow/react`, `@xyflow/system` | 13.0.3, 1.0.1 | MIT | dependência (ADR-010), editor de nós do blueprint | `LICENSE` dos pacotes, 2026-12-02 [confirmado] |
| `zustand`, `classcat` | 5.1.0, 5.0.5 | MIT | transitiva (do `@xyflow/react`) | `LICENSE` e `LICENSE.md` dos pacotes, 2026-12-02 [confirmado] |
| `react-compiler-runtime` | 1.0.0 | MIT | transitiva (do `@xyflow/react`) | o tarball não traz LICENSE; o pacote sai de `compiler/packages/react-compiler-runtime` em github.com/facebook/react, coberto pelo `LICENSE` da raiz, 2026-12-02 [confirmado] |
| `d3-color` 3.1.1, `d3-dispatch` 3.0.2, `d3-drag` 3.0.1, `d3-interpolate` 3.0.2, `d3-selection` 3.0.1, `d3-timer` 3.0.2, `d3-transition` 3.0.2, `d3-zoom` 3.0.1 | — | ISC (adendo ao ADR-017) | transitiva (do `@xyflow/system`) | `LICENSE` de cada pacote, 2026-12-02 [confirmado] |
| `d3-ease` | 3.0.2 | BSD-3-Clause | transitiva (do `d3-transition`) | `LICENSE` do pacote, 2026-12-02 [confirmado] |
| `@types/d3-color`, `@types/d3-drag`, `@types/d3-interpolate`, `@types/d3-selection`, `@types/d3-transition`, `@types/d3-zoom` | 3.1.3, 3.0.7, 3.0.4, 3.0.13, 3.0.9, 3.0.9 | MIT | transitiva (do `@xyflow/system`) | `LICENSE` dos pacotes, 2026-12-02 [confirmado] |

### Teste e build (não distribuídos, ADR-017 e ADR-018)

| Dependência | Versão | Licença | Conferido em |
| --- | --- | --- | --- |
| `typescript` | 7.0.2 | Apache-2.0 | `LICENSE` do pacote, 2026-11-29 [confirmado] |
| `vite`, `@vitejs/plugin-react` | 8.4.0, 6.3.0 | MIT | `LICENSE.md` e `LICENSE` dos pacotes, 2026-11-29 [confirmado] |
| `vitest` | 5.1.2 | MIT | `LICENSE.md` do pacote, 2026-11-29 [confirmado] |
| `happy-dom` | 21.0.4 | MIT | `LICENSE` do pacote, 2026-11-29 [confirmado]. Escolhido no lugar do jsdom 31, que traz `lru-cache` 11 (BlueOak-1.0.0, fora da lista do ADR-018) |
| `@testing-library/react`, `@testing-library/dom` | 16.3.3, 10.4.2 | MIT | `LICENSE` dos pacotes, 2026-11-29 [confirmado] |
| `@playwright/test` e o Chromium que ele instala | 1.65.1 | Apache-2.0 | `LICENSE` do pacote, 2026-11-29 [confirmado] |
| `@types/react`, `@types/react-dom`, `@types/node` | 19.3.3, 19.3.0, 24.19.4 | MIT | `LICENSE` dos pacotes, 2026-11-29 [confirmado] |
| `@axe-core/playwright`, `axe-core` | 4.14.1 | MPL-2.0 (ADR-018, só no teste; o axe-core embute trechos MIT listados em `LICENSE-3RD-PARTY.txt`) | `LICENSE` dos pacotes, 2026-11-30 [confirmado] |

### Dados geográficos (ADR-021)

| Dados | Origem | Condições | Conferido em |
| --- | --- | --- | --- |
| Recorte das Unidades da Federação (`web/archboard-react/src/widgets/mapa/br-uf.json`) | IBGE, API de malhas v4, `qualidade=minima`, obtida em 2026-11-30; a API não informa o ano da malha | Dados públicos sem licença explícita; crédito "Fonte: IBGE" visível no widget e no `NOTICE`; limites aproximados, não oficiais, conforme o "Leia-me" da Malha Municipal Digital 2022, o mais recente publicado | Página de malhas e "Leia-me" de 2022, 2026-11-30 [confirmado] |

## Aplicação web do modo serviço (`web/archboard-web`)

Não publicada: vai na imagem do `archboard-server` (ADR-027). Usa o pacote `@archbase/archboard-react` e as mesmas dependências de par dele; conferida no CI pelo mesmo `scripts/verificar-licencas-npm.mjs`. Além do que está acima:

| Dependência | Versão | Licença | Tipo | Conferido em |
| --- | --- | --- | --- | --- |
| `oidc-client-ts` | 3.5.0 | Apache-2.0 | dependência | `LICENSE` do pacote, 2026-12-04 [confirmado] |
| `jwt-decode` | 4.0.0 | MIT | dependência (transitiva) | `LICENSE` do pacote, 2026-12-04 [confirmado] |

## Site de documentação (`site/`, ADR-029)

Só build: o resultado é o site estático no GitHub Pages, fora dos artefatos do produto. A árvore inteira (1415 pacotes em 04/12/2026) é conferida no CI por `scripts/verificar-licencas-npm.mjs`, com as listas do ADR-018 e do adendo de 04/12/2026 (site). Dependências diretas:

| Dependência | Versão | Licença | Conferido em |
| --- | --- | --- | --- |
| `@docusaurus/core`, `@docusaurus/preset-classic`, `@docusaurus/theme-mermaid` | 3.10.2 | MIT | `LICENSE` do pacote, 2026-12-04 [confirmado] |
| `@easyops-cn/docusaurus-search-local` | 0.55.3 | MIT | campo `license` do `package.json`; o pacote não traz o arquivo, 2026-12-04 [confirmado no package.json] |
| `@mdx-js/react` | 3.1.1 | MIT | `license` do pacote, 2026-12-04 [confirmado] |
| `clsx` | 2.1.1 | MIT | `license` do pacote, 2026-12-04 [confirmado] |
| `prism-react-renderer` | 2.4.1 | MIT | `LICENSE` do pacote, 2026-12-04 [confirmado] |
| `react`, `react-dom` | 19.3.1 | MIT | `LICENSE` do pacote, 2026-12-04 [confirmado] |

Transitivas fora de MIT, ISC, Apache-2.0 e BSD, admitidas pelo adendo ao ADR-018: `mdn-data` e `robust-predicates` (CC0-1.0, Unlicense), `graceful-fs` e `sax` (BlueOak-1.0.0), `caniuse-lite` (CC-BY-4.0, dados usados no build) e `lunr-languages` (MPL-1.1, sem modificação na busca do site).

## Flutter (`flutter/archboard_flutter`)

Pacote `archboard_flutter`, publicado no pub.dev (add-flutter-renderer, ADR-014). O Flutter SDK (`flutter`, `sky_engine`,
BSD-3-Clause, com as licenças do engine) é a plataforma do app hospedeiro, que o fornece; não é distribuído pelo
pacote. A verificação roda no CI: `dart run tool/verificar_licencas.dart`.

### Produção

| Dependência | Versão | Licença | Exceção | Escopo | Conferido em |
| --- | --- | --- | --- | --- | --- |
| `async` | 2.13.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `characters` | 1.4.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `collection` | 1.19.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `http` | 1.6.0 | BSD-3-Clause | — | produção | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `http_parser` | 4.1.3 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-12, igual ao da 4.1.2 [confirmado] |
| `clock` | 1.1.2 | Apache-2.0 | — | produção (direta desde a tarefa 7.1) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `equatable` | 3.0.0 | MIT | — | produção (transitiva, do `fl_chart`) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-06 [confirmado] |
| `fl_chart` | 1.3.2 | MIT | — | produção | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-06 [confirmado] |
| `intl` | 0.20.3 | BSD-3-Clause | — | produção | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `material_color_utilities` | 0.13.0 | Apache-2.0 | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `meta` | 1.17.0 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `path` | 1.9.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `source_span` | 1.10.2 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `string_scanner` | 1.4.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `term_glyph` | 1.2.2 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `typed_data` | 1.4.0 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `vector_math` | 2.2.0 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |
| `web` | 1.1.1 | BSD-3-Clause | — | produção (transitiva) | `LICENSE` do pacote no pub.dev (cache do pub), 2026-12-05 [confirmado] |

### Dados geográficos (ADR-021, adendo de 08/12/2026)

| Dados | Origem | Condições | Conferido em |
| --- | --- | --- | --- |
| Recorte das Unidades da Federação (`flutter/archboard_flutter/assets/br-uf.json`) | Cópia byte a byte de `web/archboard-react/src/widgets/mapa/br-uf.json` (IBGE, API de malhas v4, `qualidade=minima`, obtida em 2026-11-30); o teste `test/visualizador/mapa_test.dart` confere que as duas cópias são idênticas | As mesmas do pacote React: dados públicos sem licença explícita; crédito "Fonte: IBGE" visível no widget e no `NOTICE` do pacote; limites aproximados, não oficiais | Adendo de 08/12/2026 ao ADR-021, aprovado no merge do PR #160 [confirmado] |
