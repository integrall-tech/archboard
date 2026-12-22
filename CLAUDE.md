# CLAUDE.md — ArchBoard

Editor e visualizador de painéis de indicadores da IntegrAllTech. Um núcleo Java entregue como biblioteca embarcável (primeiro hospedeiro: VendaX) e como serviço independente; frontend React; visualizador nativo em Flutter.

A especificação está aprovada. O trabalho é implementá-la, não redesenhá-la.

## Fontes, nesta ordem

1. `CONSTITUTION.md`: princípios e invariantes. Nada pode violá-los.
2. `docs/adr/`: ADR-001 a ADR-030, aceitos.
3. `docs/rfc/`: RFC-001 (arquitetura), RFC-002 (dados e segurança), RFC-005 (catálogo de configuração). RFC-003 e RFC-004 nas fases de frontend, interações e IA.
4. `openspec/project.md`: convenções e ordem dos nove change packages.
5. `docs/prototipo/contrato-de-telas.md` e `prototype/index.html`: o protótipo é contrato de tela.

## Regras

- **Spec-Driven Development.** Só se implementa o que está num change package de `openspec/changes/`. Se faltar algo, parar e propor a alteração na especificação; não inventar.
- **ADR primeiro.** Decisão de arquitetura nova vira ADR numerado, proposto ao decisor antes do código.
- **O que varia é parâmetro do catálogo (RFC-005).** Nada de propriedade solta nem constante para o que está no catálogo. Parâmetro novo entra antes na RFC-005 e no change package.
- **Invariantes de segurança sem parâmetro:** isolamento por tenant; escopo vindo do servidor; navegador sem SQL, URL ou credencial; segredos que não saem do servidor; painéis sem JavaScript de autor; IA que só propõe; datasets sem escrita no banco de origem.
- **Dependências por módulo:**
  - `archboard-core`: só JDK 17 e Jackson (ADR-003, ADR-016). Sem Spring, sem Archbase.
  - `archboard-jpa`, `archboard-rest`, `archboard-mqtt` e `archboard-assistant`: sem Archbase. O cliente MQTT fica só no `archboard-mqtt` (ADR-025); o cliente do provedor de modelo, só no `archboard-assistant`, com JDK e Jackson (ADR-026).
  - Archbase só em `archboard-archbase` (Java 25, exigência do Archbase; linha 4.1.1, ADR-030). Nesse módulo, seguir as skills de `.claude` do `archbase-java-boilerplate`.
  - Spring Boot 4.1.2 e Jackson 3, a linha do Archbase 4.1.1 para o qual o VendaX-ERP migra (ADR-030). Os demais módulos compilam com `--release 17`.
  - Servidor web: Jetty, o padrão da empresa, no `archboard-server` e no exemplo (ADR-030). A biblioteca não escolhe servidor.
- **Regra de negócio fica no núcleo.** Starter e servidor só configuram.
- **Nome dos pacotes publicados:** todo artefato publicado (Maven Central, npm, pub.dev) tem nome começando por `archboard` (`archboard-core`, `@archbase/archboard-react`, `archboard_flutter`).
- **Licença do projeto:** Apache-2.0 (`LICENSE`, `NOTICE`). Código novo segue a mesma licença.
- **Licenças de dependências:** só MIT (inclusive MIT-0), ISC, Apache-2.0 e BSD (MIT-0 e ISC por adendos ao ADR-017). Conferir o arquivo LICENSE de cada dependência antes de adicionar e registrar em `THIRD_PARTY.md`. GPL, AGPL, SSPL e source-available são proibidas, inclusive transitivas. Exceções só as do ADR-017 (APIs Jakarta, escopo de teste, `examples/`) e, para ferramentas que rodam só no build, as do ADR-018. O Archbase é registrado como dependência interna.
- **DataVisool:** nenhum código, estilo, ícone ou texto. Foi só referência conceitual.
- **Protótipo como contrato:** as telas usam os mesmos `data-screen` e `data-testid`; os testes E2E usam `prototype/fixtures.json`.
- **Documentos:** afirmações técnicas marcadas com `[confirmado]` ou `[inferência]`.
- **Idiomas:** nenhum texto de interface ou de mensagem fixo no código; pt-BR, en-US e es por resource bundles. Erros em `problem+json` com `code` estável e os valores como extensões.
- **Idioma do projeto:** documentos, mensagens de commit e comentários em português. Palavras-chave do OpenSpec (`Requirement`, `Scenario`, `SHALL`, `MUST`, `WHEN`, `THEN`, `AND`) em inglês.

## Git

- Fluxo `feature/*` → `develop` → `main`. Nunca commit direto na `main`.
- Um branch por grupo de tarefas do change package (ex.: `feature/core-1-estrutura`).
- Remoto: github.com/integrall-tech/archboard (público). CI no GitHub Actions (`.github/workflows/`): OpenSpec, build, testes e licenças em todo pull request; publicação por tag de cada parte (`java-v*`; depois `react-v*` e `flutter-v*`) no Maven Central e no npm, como no reportlenz (ADR-019).
- `main` e `develop` são protegidas: mudança entra só por pull request, com o CI verde. Abrir os pull requests com `gh pr create --base develop`.
- Marcar cada item do `tasks.md` ao concluí-lo, junto com os testes correspondentes.
- Depois de mexer em specs: `openspec validate --all --strict`.

## Estrutura (ADR-013)

```
archboard/
  CONSTITUTION.md  docs/  openspec/  prototype/
  schema/     JSON Schema do painel, scripts de geração, schema/generated/ts
  java/       módulos Maven (groupId e pacote base tech.integrall.archboard)
  web/        archboard-react e a aplicação web do modo serviço
  flutter/    archboard_flutter
  examples/   aplicação Spring Boot embarcando o starter
```

## Pacote em andamento

`complete-scheduled-delivery` (idioma de quem recebe, imagens e código do erro no envio agendado; adendo de 22/12/2026 ao ADR-031), em PRs por grupo de tarefas. Os nove pacotes de `openspec/project.md` estão concluídos. Concluídos e arquivados em `openspec/changes/archive/`, com as specs em `openspec/specs/`: `add-core-foundation`; `add-viewer-and-widgets` e `add-grid-designer`, mais os ajustes de ícones e de lista; `add-free-canvas` (Java e React `0.3.0`); `add-http-and-stream-datasets` (datasets `http` e `stream`, conexões com tipo, módulo `archboard-mqtt`, ADR-025), publicado como Java e React `0.4.0`; `add-blueprint` (grafo de interações, linguagem de expressões restrita com interpretadores TypeScript e Java e suíte de conformidade comum, ADR-008 e adendo), publicado como Java e React `0.5.0`; `add-design-assistant` (assistente de IA no designer: interface `DesignAssistant` no núcleo, implementação padrão no módulo `archboard-assistant` sobre o OpenRouter, chave numa conexão `llm` do tenant ou na instalação, ADR-009 e adendo, ADR-026 e adendo), publicado como Java e React `0.6.0`. `add-templates-packages-server` (templates, pacotes e modo serviço: repositório de arquivos e widgets `image` e `iframe`, templates, pacotes com importação atômica, módulo `archboard-server` com JWT, aplicação web `web/archboard-web` com OIDC e PKCE, imagem Docker e incorporação por iframe; ADR-027, ADR-028 e adendos), publicado como Java e React `0.7.0` e imagem `ghcr.io/integrall-tech/archboard-server:0.7.0` (tag `server-v0.7.0`). Depois, a versão `0.8.0` (Java e imagem; o React fica na `0.7.0`, sem mudança) trouxe o Jetty no modo serviço e o Archbase 4.1.1 com o Spring Boot 4.1.2 (ADR-030), para o VendaX-ERP. Por último, `add-flutter-renderer` (visualizador nativo em Flutter, ADR-014, fases A e B), publicado no pub.dev como `archboard_flutter` `0.1.0` (tags `flutter-v*` depois). Depois, `fix-variable-path-validation` (validação da publicação aceita `{{periodo.inicio}}` e `{{periodo.fim}}`), publicado como React `0.7.1`, junto com o painel esquerdo do designer em 242 px. Depois, `fix-control-blueprint-validation` (validação da publicação aceita o controle sem variável que aciona o blueprint), publicado como React `0.7.2`, para o VendaX Delivery e o Cargo. Depois, `add-host-finishing` (datas na tabela pelo tipo do campo, `variables` no `DashboardEditor` e slots de `publish.slots` sugeridos na publicação), publicado como React `0.8.0`; a parte do Flutter sai na próxima versão dele. Depois, `fix-autosave-on-exit` (fechar o editor não perde a última alteração), publicado como React `0.8.1`. Depois, `fix-publish-target-suggestions` (a sugestão de destino idêntica ao campo sai da lista e não cobre o botão de publicar), publicado como React `0.8.2`. Depois, `add-param-options` (opções de parâmetro declaradas pela fonte, lista de escolha e sim/não no designer; ADR-031, item 13), publicado como Java e React `0.9.0`. Depois, `add-scheduled-delivery` (envio agendado de painéis: agenda por painel, interfaces do hospedeiro, desenho pelo Chromium no módulo novo `archboard-render`, `DashboardSnapshot` e `DashboardSchedules`; ADR-031), publicado como Java e React `0.10.0`. Trabalho novo entra como change package novo, proposto antes do código.
