# ADR-013 — Nome ArchBoard e repositório único

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Decisão

1. O produto se chama **ArchBoard**.
2. Todo o código fica num repositório único, `archboard`.

## Nomes

| Item | Nome |
| --- | --- |
| Módulos Maven | `archboard-core`, `archboard-jpa`, `archboard-rest`, `archboard-archbase`, `archboard-spring-boot-starter`, `archboard-server` |
| Pacote npm | `@archbase/archboard-react` |
| Pacote Dart | `archboard_flutter` |
| Prefixo de configuração | `archboard.*` |
| Schema do banco (padrão) | `archboard` |
| Caminho da API (padrão) | `/api/archboard/v1` |
| Formato de pacote | `archboard-package` |
| Provider React | `ArchBoardProvider` |

O `groupId` Maven é `tech.integrall.archboard` e o pacote npm é `@archbase/archboard-react` (ADR-019).

## Estrutura do repositório

```
archboard/
  CONSTITUTION.md
  docs/            adr, rfc, prototipo
  openspec/        project.md, specs, changes
  prototype/       index.html, fixtures.json
  schema/          JSON Schema do painel, gramática e suíte de conformidade das expressões
  java/            módulos Maven
  web/             archboard-react e a aplicação web do modo serviço
  flutter/         archboard_flutter e app de exemplo
  examples/        aplicação Spring Boot embarcando o starter
```

A pasta `schema/` é a fonte única para Java, TypeScript e Dart: tipos gerados e suíte de conformidade lida pelos três.

## Consequências

- Uma mudança de formato altera esquema, núcleo, web e Flutter no mesmo pull request.
- O pipeline constrói e publica só a parte alterada, na main, conforme o fluxo feature → develop → main. A publicação é por tag de cada parte, no Maven Central e no npm (ADR-019).
- As três partes têm versão própria; a compatibilidade entre elas é dada pelo `schemaVersion` e pela versão da API.

## Adendo de 04/12/2026 — Pasta `site/` (ADR-029, proposto)

A estrutura ganha `site/`: o site de documentação em Docusaurus, com diagramas e capturas geradas por script. Fica neste repositório pelo item 2 deste ADR.

