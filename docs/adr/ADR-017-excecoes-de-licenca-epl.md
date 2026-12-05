# ADR-017 — Exceções de licença para APIs Jakarta, testes e exemplos

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O ADR-001 e o ADR-010 só admitem MIT, Apache-2.0 e BSD. Mas o stack do backend (Spring Boot 4.1.1, JPA, Spring MVC, ADR-003) depende de artefatos que a Eclipse Foundation publica com outras licenças:

| Artefato | Licença declarada | Situação |
| --- | --- | --- |
| `jakarta.persistence-api` 3.2.0 | EPL-2.0 ou EDL-1.0 | [confirmado no pom] |
| `jakarta.servlet-api` 6.1.0 | EPL-2.0 ou GPL-2.0 com Classpath Exception | [confirmado no pom] |
| Demais APIs Jakarta puxadas pelo Spring e pelo Hibernate (ex.: `jakarta.transaction-api`, `jakarta.annotation-api`) | EPL-2.0, em geral com GPL-2.0 + CPE como alternativa | [inferência; conferir cada uma no build] |
| JUnit Jupiter 6.0.3 | EPL-2.0 | [inferência; conferir o LICENSE no build] |
| Logback, via `spring-boot-starter-logging` | EPL-1.0 ou LGPL-2.1 | [inferência; conferir o LICENSE no build] |

Sem uma regra para esses casos, JPA, Spring MVC e os testes não podem entrar. O Hibernate ORM 7 não precisa de exceção: é Apache-2.0 [confirmado no `META-INF/LICENSE.txt` do 7.4.15.Final].

## Decisão

Ficam admitidas, além de MIT, Apache-2.0 e BSD, só as três exceções abaixo:

1. **APIs de especificação Jakarta EE** publicadas pela Eclipse Foundation (`jakarta.*-api`), sob EPL-2.0. Quando houver opção de licença, o projeto usa a mais permissiva: EDL-1.0 (BSD-3) quando existir, senão EPL-2.0. Nunca usa a alternativa GPL. Na biblioteca, essas APIs entram em escopo `provided` sempre que o hospedeiro as fornece (Servlet).
2. **Dependências só de teste** sob EPL-1.0 ou EPL-2.0 (JUnit, por exemplo). Não entram em nenhum artefato publicado.
3. **Dependências de `examples/`** sob EPL-1.0, EPL-2.0 ou LGPL-2.1 com ligação dinâmica (Logback, por exemplo). A aplicação de exemplo não é publicada como produto. Os módulos da biblioteca (`core`, `jpa`, `rest`, `starter`, `archbase`) excluem `spring-boot-starter-logging` e dependem só da fachada SLF4J (MIT).

Regras que continuam valendo:

- GPL, AGPL, SSPL e source-available seguem proibidas, inclusive transitivas, fora a alternativa GPL de um artefato que também ofereça EPL ou EDL, que não é usada.
- Cada artefato admitido por exceção é registrado em `THIRD_PARTY.md`, com a licença escolhida, a exceção aplicada (1, 2 ou 3) e o escopo Maven.
- A auditoria de licenças do pipeline usa lista permitida por licença e por escopo. EPL em escopo `compile` ou `runtime` fora de `jakarta.*` faz o build falhar, e LGPL fora de `examples/` também.
- Dependência nova que precise de outra exceção exige ADR.

## Adendo de 02/12/2026: MIT-0

A licença **MIT-0** ("MIT No Attribution") é admitida como parte da família MIT, em qualquer escopo. É a MIT sem a cláusula que obriga a manter o aviso de copyright: tudo o que a MIT permite, com uma obrigação a menos. É aprovada pela OSI. O primeiro uso é o `org.reactivestreams:reactive-streams` 1.0.4, dependência do RxJava 2, que o HiveMQ MQTT Client usa no módulo `archboard-mqtt` (ADR-025). Decisão do decisor em 02/12/2026, entre três opções: aceitar a MIT-0, voltar ao Eclipse Paho ou escrever um cliente MQTT próprio. [confirmado: `LICENSE` de github.com/reactive-streams/reactive-streams-jvm na tag v1.0.4]

## Adendo de 02/12/2026: ISC

A licença **ISC** é admitida em qualquer escopo, inclusive no que chega ao hospedeiro. É a MIT simplificada: permite usar, copiar, modificar e distribuir para qualquer fim e só pede manter o aviso de copyright e de permissão. É aprovada pela OSI. Antes, era aceita só em ferramentas de build (ADR-018), e o ADR-020 pesou contra o VChart e o Recharts por terem pacotes ISC na árvore; esse critério deixa de valer, sem reabrir a escolha do ADR-020, que tinha outros motivos.

O primeiro uso é o `@xyflow/react` 13.0.3 (MIT), editor de nós do blueprint escolhido no ADR-010. Ele traz oito pacotes do D3 sob ISC: `d3-color`, `d3-dispatch`, `d3-drag`, `d3-interpolate`, `d3-selection`, `d3-timer`, `d3-transition` e `d3-zoom`. Decisão do decisor em 02/12/2026, entre duas opções: aceitar a ISC ou escrever um editor de nós próprio sobre o palco do `add-free-canvas`. A exceção é só para a ISC; as demais licenças seguem como estavam. [confirmado: `LICENSE` de cada pacote, versão instalada pelo `@xyflow/react` 13.0.3]

## Consequências

- O backend pode usar JPA, Spring MVC e JUnit sem mudar a arquitetura do ADR-003.
- Os artefatos publicados da biblioteca carregam, além de MIT, Apache e BSD, só APIs Jakarta, quase todas fornecidas pelo próprio hospedeiro.
- A auditoria fica mais complexa: considera escopo e módulo, não só a licença.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Manter só MIT, Apache e BSD | Impede JPA, Spring MVC e JUnit; inviabiliza o ADR-003 |
| Admitir EPL em geral | Abre demais; a necessidade é restrita a APIs Jakarta, testes e exemplos |
| TestNG (Apache-2.0) no lugar de JUnit | Diverge do padrão dos produtos da casa e do suporte de teste do Spring Boot |

## Adendo de 04/12/2026 — Runtime Java na imagem do modo serviço

A imagem Docker do `archboard-server` (ADR-027) leva o JRE da `eclipse-temurin`, distribuído sob GPLv2 com Classpath Exception. É o mesmo runtime que já executa o projeto em qualquer instalação, e a Classpath Exception permite rodar código de qualquer licença sobre ele. Fica admitido como **exceção de plataforma**, só para o runtime Java dentro da imagem. A regra para dependências do código não muda: GPL, AGPL, SSPL e source-available continuam proibidas, inclusive transitivas. Decisão do decisor em 04/12/2026.

## Adendo de 04/12/2026 — Schemas XML embutidos no Tomcat (exceção 4)

O `tomcat-embed-core`, servidor web padrão do Spring Boot e o mesmo que o VendaX usa, é Apache-2.0. O jar dele, porém, embute 58 arquivos de esquema XML (XSD e DTD) de descritores de implantação, em `jakarta/servlet/resources`. Pelo LICENSE do próprio jar, os do Java EE são CDDL-1.0 e os do Jakarta EE, EPL-2.0. [confirmado no `META-INF/LICENSE` do `tomcat-embed-core` 11.0.24, 04/12/2026]

Como o `archboard-server` vai na imagem Docker (ADR-027), esses arquivos são distribuídos. Fica admitida a **exceção 4**: os schemas XML embutidos no `tomcat-embed-core`, sob CDDL-1.0 e EPL-2.0, distribuídos sem modificação dentro do jar do Tomcat. São arquivos de dados para validar descritores, e não código ligado ao ArchBoard. A exceção não vale para nenhuma outra dependência sob CDDL ou EPL fora das exceções 1 a 3. Decisão do decisor em 04/12/2026.

Alternativas consideradas: trocar o Tomcat pelo Jetty (EPL-2.0 ou Apache-2.0, a conferir se também embute schemas e diferente do servidor do VendaX) e retirar os schemas do jar na montagem da imagem (frágil, e altera um artefato de terceiros).

## Adendo de 04/12/2026 — Sistema base da imagem do modo serviço

A imagem `eclipse-temurin:21-jre-noble` leva, além do JRE, o sistema base do Ubuntu 24.04 (bash, coreutils, glibc e outros pacotes sob GPL, LGPL e licenças variadas). Como o JRE, é **plataforma**: são programas e bibliotecas do sistema operacional, executados como processos separados ou ligados pelo próprio JRE, e não dependências do código do ArchBoard. A exceção de plataforma do adendo de 04/12/2026 ("Runtime Java na imagem do modo serviço") passa a cobrir também o sistema base da imagem `eclipse-temurin`, sem modificação. A regra para dependências do código continua a mesma. Decisão do decisor em 04/12/2026 (aprovada no merge do PR #136).

## Adendo de 05/12/2026 — Jetty no lugar do Tomcat (revisão da exceção 4)

O ADR-030 troca o Tomcat pelo Jetty no `archboard-server`. Com isso, o `tomcat-embed-core` e os 58 esquemas XML dele saem da imagem, e a exceção 4 do adendo de 04/12/2026 deixa de ter objeto. O adendo de 04/12/2026 dizia que o Tomcat era o servidor do VendaX; estava errado, porque o VendaX usa Jetty (ADR-030).

O que entra na imagem com o Jetty 12.1:

- **Os jars do Jetty** (`org.eclipse.jetty*`), de licença dupla EPL-2.0 ou Apache-2.0. O ArchBoard usa a Apache-2.0, dentro da lista permitida, sem exceção. [confirmado no `<licenses>` do `jetty-project` 12.1.14, que declara as duas, 05/12/2026; os jars não trazem arquivo LICENSE]
- **As APIs Jakarta que o Jetty puxa:**
  - `jakarta.websocket-api` e `jakarta.websocket-client-api` 2.2.0 e `jakarta.interceptor-api` 2.2.0, sob EPL-2.0 com a GPL-2.0 com CPE como licença secundária, entram pela exceção 1, como a `jakarta.servlet-api`;
  - `jakarta.enterprise.cdi-api` e `jakarta.enterprise.lang-model` 4.1.0 são Apache-2.0.
  - [confirmado nos LICENSE dos jars e nos POMs, 05/12/2026]
- **Três esquemas públicos do W3C dentro do `jetty-xml`:** `xml.xsd`, `XMLSchema.dtd` e `datatypes.dtd`, ao lado dos DTDs de configuração do próprio Jetty. Os arquivos não trazem cabeçalho de licença.
  - [confirmado na listagem do `jetty-xml-12.1.14.jar`, 05/12/2026]
  - O W3C publica esses esquemas sob a licença de documentos e software do W3C, que permite redistribuir sem modificação. [inferência, pela origem declarada nos arquivos ("-//W3C//DTD XMLSCHEMA 200102//EN"); a licença do W3C não está na lista permitida]

**Exceção 4, revista [proposto ao decisor]:** os esquemas públicos do W3C embutidos no `jetty-xml`, distribuídos sem modificação dentro do jar do Jetty. Como na versão anterior, são arquivos de dados para validar XML, e não código ligado ao ArchBoard. A exceção não vale para nenhum outro arquivo sob a licença do W3C nem para outra dependência.
