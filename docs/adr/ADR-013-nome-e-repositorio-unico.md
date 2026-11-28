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
| Pacote npm | `archboard-react` |
| Pacote Dart | `archboard_flutter` |
| Prefixo de configuração | `archboard.*` |
| Schema do banco (padrão) | `archboard` |
| Caminho da API (padrão) | `/api/archboard/v1` |
| Formato de pacote | `archboard-package` |
| Provider React | `ArchBoardProvider` |

O `groupId` Maven e o escopo npm seguem o padrão dos demais produtos da casa e são definidos na criação do repositório.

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
- O pipeline constrói e publica só a parte alterada, na main, conforme o fluxo feature → develop → main.
- As três partes têm versão própria; a compatibilidade entre elas é dada pelo `schemaVersion` e pela versão da API.
