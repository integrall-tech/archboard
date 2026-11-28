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
