# Projeto: ArchBoard

## Propósito

ArchBoard: editor e visualizador de painéis de indicadores, entregue como biblioteca Java embarcável e como serviço independente, com frontend em React e visualizador nativo em Flutter.

## Stack

- Java 17 como alvo de compilação de `core`, `jpa`, `rest` e starter (`--release 17`); `archboard-archbase` em Java 25, exigência do Archbase [confirmado no pom do VendaX]
- Spring Boot 4.1.2 e Jackson 3, a mesma linha do BOM do Archbase 4.1.1, para o qual o VendaX-ERP migra (ADR-030) [confirmado no ~/.m2]; JPA; PostgreSQL 15+; Jetty como servidor web do modo serviço e do exemplo (ADR-030)
- React 19, TypeScript, Mantine, ECharts e TanStack Table (ADR-020), react-grid-layout v2
- Flutter, pacote `archboard_flutter` (só visualizador)
- Repositório único: `java/`, `web/`, `flutter/`, `schema/` (ADR-013)

## Convenções

- Documentos em português. Palavras-chave do OpenSpec (`Requirement`, `Scenario`, `SHALL`, `MUST`, `WHEN`, `THEN`, `AND`) ficam em inglês para a validação da ferramenta.
- Decisões em `docs/adr`, desenho em `docs/rfc`. Um change package cita os ADRs e RFCs em que se apoia.
- Afirmações técnicas levam `[confirmado]` ou `[inferência]`.
- O protótipo em `prototype/index.html` é contrato de tela: mesmos `data-screen`, `data-testid` e dados falsos (`prototype/fixtures.json`) nos testes E2E.
- Fluxo de branches: feature → develop → main. Sem commit direto na main.
- Nenhum código, estilo ou recurso do DataVisool entra no repositório (ADR-001).

## Invariantes

1. Toda tabela de tenant tem `tenant_id NOT NULL` e toda consulta filtra por ele. Recursos da plataforma ficam em tabelas próprias.
2. O navegador nunca envia SQL, URL ou credencial (ADR-007).
3. `archboard-core` não depende de Spring nem de Archbase (ADR-003).
4. Nenhuma dependência GPL, AGPL, SSPL ou source-available (ADR-010).
5. Nenhum texto de interface fixo no código; idiomas pela configuração (padrão pt-BR, en-US e es).
6. O que varia entre instalações, tenants ou painéis é parâmetro do catálogo (ADR-015, RFC-005); código não lê propriedade solta.

## Ordem dos change packages

| Ordem | Change | Depende de |
| --- | --- | --- |
| 1 | `add-core-foundation` | — |
| 2 | `add-viewer-and-widgets` | 1 |
| 3 | `add-grid-designer` | 2 |
| 4 | `add-free-canvas` | 3 |
| 5 | `add-http-and-stream-datasets` | 1, 2 |
| 6 | `add-blueprint` | 3 |
| 7 | `add-design-assistant` | 3 |
| 8 | `add-templates-packages-server` | 3 |
| 9 | `add-flutter-renderer` | 2, 4, 5, 6 |
