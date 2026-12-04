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

