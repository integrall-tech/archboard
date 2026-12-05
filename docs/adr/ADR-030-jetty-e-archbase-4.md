# ADR-030 — Jetty como servidor web e Archbase 4

- **Status:** Aceito
- **Data:** 05/12/2026
- **Decisor:** Edson Martins. Decisão em 05/12/2026: "Nosso padrão é Jetty, precisamos ajustar o archboard se necessário" e "podemos já atualizar o archboard para última versão do archbase".
- **Altera:** ADR-003 (versão do Archbase do adaptador), ADR-017 (exceção 4, no adendo de 05/12/2026) e ADR-027 (servidor web do modo serviço)

## Contexto

1. O VendaX-ERP, primeiro hospedeiro (ADR-001), roda em Jetty. O `vendax-erp-rest` exclui o `spring-boot-starter-tomcat` e usa o `spring-boot-starter-jetty`. [confirmado no `pom.xml` do `vendax-erp-rest`, 05/12/2026]
   - O ADR-017 (adendo de 04/12/2026) dizia que o Tomcat era "o mesmo que o VendaX usa". Estava errado.
2. Jetty é o servidor padrão da IntegrAllTech. [decisão do decisor, 05/12/2026]
3. Os módulos da biblioteca não escolhem servidor:
   - o `archboard-rest` depende só do `spring-webmvc`;
   - o servidor vem do `spring-boot-starter-webmvc`, e só o `archboard-server` e o `examples/archboard-exemplo` o declaram. [confirmado nos POMs]
4. O ERP vai migrar do Archbase 3.4.5 para o 4.1.1, a última versão publicada.
   - O BOM do Archbase 4.1.1 é o do Spring Boot 4.1.2. [confirmado no `archbase-app-framework-4.1.1.pom` e no `maven-metadata.xml` do Maven Central, 05/12/2026]
   - O `archboard-archbase` usa só seis tipos do Archbase, e todos existem no 4.1.1 com a mesma assinatura: `ArchbaseTenantContext`, `ArchbaseSecurityEventLogger`, `UserEntity`, `ArchbaseSecurityService`, `ArchbaseRoleResolver` e o `archbase-domain-driven-design-spec`. O módulo compila e passa nos 17 testes dele com o 4.1.1 e o Spring Boot 4.1.2, sem mudar código. [confirmado no build local, 05/12/2026]
5. A Archbase React 4.18.0 fixa o `@mantine/core` em 9.8.3, dentro da faixa `^9.8.3` que o `@archbase/archboard-react` já pede. O pacote React do ArchBoard não muda: quem sobe é o hospedeiro. [confirmado no `npm view @archbase/core@4.18.0`, 05/12/2026]

## Decisão

1. **Jetty no modo serviço e na aplicação de exemplo.**
   - O `archboard-server` e o `archboard-exemplo` excluem o `spring-boot-starter-tomcat` e usam o `spring-boot-starter-jetty`, como o VendaX.
   - O servidor do modo serviço continua sem Logback (ADR-017).
   - A suíte comum da API (`ApiSuiteContract`) e o E2E do servidor passam a rodar em Jetty, que é o servidor dos hospedeiros.
2. **A biblioteca continua sem servidor.** O starter não traz Tomcat nem Jetty, e o hospedeiro escolhe. Nada no código depende de API de um servidor específico.
3. **Archbase 4.1.1 e Spring Boot 4.1.2.**
   - O `archboard-archbase` compila contra o Archbase 4.1.1 (`provided`, ADR-003).
   - Todos os módulos usam o BOM do Spring Boot 4.1.2, a linha do Archbase 4.1.1.
   - A linha testada do adaptador passa a ser a do Archbase 4.
   - Os seis tipos usados têm a mesma assinatura no 3.4.4 e no 4.1.1, e o Archbase entra como `provided`. Por isso o jar novo deve rodar também num hospedeiro no Archbase 3.4.x, como o `vendax.ai/core` (3.4.4). [inferência, pela compilação nas duas versões; conferir quando o `vendax.ai` adotar o ArchBoard]
4. **Licenças.**
   - Os jars do Jetty 12 são de licença dupla, EPL-2.0 ou Apache-2.0, e o ArchBoard usa a Apache-2.0.
   - As APIs Jakarta que o Jetty traz (`websocket`, `interceptor`) entram pela exceção 1 do ADR-017.
   - O Tomcat sai da imagem, e com ele a exceção 4 original. A revisão dela fica no adendo de 05/12/2026 ao ADR-017.

## Medido na troca (05/12/2026)

- O build Java inteiro passa com o Archbase 4.1.1, o Spring Boot 4.1.2 e o Jetty 12.1.14: testes, licenças e `THIRD_PARTY.md`. O servidor de teste do `archboard-server` sobe em Jetty (`ServidorE2ETest`, `ApiNoServidorTest`). [confirmado no build local]
- O teste de 200 espectadores do telão (ADR-011) falhou no Jetty na abertura, não na entrega.
  - O Jetty deixa a fila de aceitação no padrão da JVM (50), e o Tomcat a punha em 100 (`acceptCount`). Por isso 113 das 200 conexões abertas no mesmo instante foram recusadas com "connection reset".
  - O espectador do teste agora reconecta como o widget, e o teste passa: 4000 de 4000 entregas, p95 de 71 ms. Os números estão no ADR-011.
  - A fila de aceitação é configuração do servidor do hospedeiro. No modo serviço, aumentá-la exige um parâmetro novo na RFC-005 (proposta em aberto, não incluída neste ADR).

## Consequências

- O `THIRD_PARTY.md` troca as linhas do Tomcat pelas do Jetty e atualiza as versões que vêm do BOM do Spring Boot.
- O `tomcat-embed-el` (Apache-2.0, sem esquemas) continua, trazido pelo `spring-boot-starter-jetty-runtime`.
- A próxima versão publicada do ArchBoard (0.8.0) é a primeira para o Archbase 4 e o Jetty. O VendaX-ERP a usa depois de migrar para o Archbase 4.1.1 e para a Archbase React 4.18.0 com o Mantine 9.8.3.

## Alternativas consideradas

- **Manter o Tomcat e testar o Jetty só no hospedeiro.** Os defeitos de servidor só apareceriam no VendaX.
- **Testar nos dois servidores.** Dobraria o tempo do CI sem hospedeiro que use Tomcat.
- **Publicar um adaptador para cada linha do Archbase.** As assinaturas usadas não mudaram, e um segundo artefato só se justifica quando divergirem.
