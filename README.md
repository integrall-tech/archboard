<p align="center"><img src="docs/marca/archboard-logo-1086.png" alt="ArchBoard" width="420"></p>

# ArchBoard

[![CI](https://github.com/integrall-tech/archboard/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/integrall-tech/archboard/actions/workflows/ci.yml)

Editor e visualizador de painéis de indicadores da IntegrAllTech, multi-tenant desde a base.

O mesmo núcleo é entregue de duas formas:

- **biblioteca Java embarcável**: um starter Spring Boot que entra num produto existente (o primeiro é o VendaX);
- **serviço independente**: API e aplicação web próprias, para produtos que não são Java.

O frontend é o pacote React `archboard-react`, com Mantine, ECharts e TanStack Table. Os apps usam o visualizador nativo `archboard_flutter`.

> **Situação:** os nove pacotes da v1 estão concluídos: núcleo, visualizador e widgets, editor em grade, canvas livre com telão e link de exibição, datasets HTTP e de tempo real, interações por blueprint, assistente de IA no designer, templates, pacotes e modo serviço, e o visualizador nativo em Flutter. A parte Java está no Maven Central (`tech.integrall.archboard`), o pacote React no npm (`@archbase/archboard-react`), o modo serviço no GitHub Container Registry (`ghcr.io/integrall-tech/archboard-server`) e o visualizador Flutter no pub.dev (`archboard_flutter`).

## Telas

As capturas vêm das páginas de demonstração do pacote React (`npm run exemplo` em `web/archboard-react`), com os dados falsos do protótipo.

**Visualizador:** o painel publicado, com filtros, indicadores, gráficos e ranking.

![Visualizador](docs/telas/visualizador.png)

**Editor em grade:** biblioteca de componentes à esquerda, propriedades do widget selecionado à direita, grade de 24 colunas por breakpoint.

![Editor em grade](docs/telas/editor-grade.png)

**Editor em canvas livre:** tela fixa de 1920 × 1080 para telão, com réguas, encaixe, alças de redimensionar e girar.

![Editor em canvas livre](docs/telas/editor-canvas.png)

**Telão ao vivo:** o contador "Pedidos hoje" atualizado por tempo real, com o indicador no canto do widget.

![Telão ao vivo](docs/telas/telao-ao-vivo.png)

**Editor de blueprint:** interações como grafo de nós ligados por portas, com expressões numa linguagem restrita, sem JavaScript. À direita, a expressão validada enquanto se digita e as ligações do nó, também pelo teclado.

![Editor de blueprint](docs/telas/editor-blueprint.png)

**Assistente de IA no designer:** o autor descreve o que o painel precisa mostrar; o assistente propõe as alterações num rascunho por cima do painel, marcado como novo, alterado ou removido, e nada entra sem o autor aceitar. Aceitar é um passo de desfazer.

![Assistente de IA](docs/telas/editor-assistente.png)

Pedido vago vira pergunta: o assistente pede o dado que falta antes de propor.

![Assistente pergunta](docs/telas/assistente-pergunta.png)

No rascunho, o que muda fica marcado: novo, alterado ou removido. O painel só muda quando o autor aceita.

![Rascunho com alterações](docs/telas/assistente-rascunho.png)

Aceito, o rascunho entra no painel como um passo de desfazer.

![Rascunho aceito](docs/telas/assistente-aceito.png)

**Chave do modelo de IA:** cada tenant pode ter a própria, numa conexão "Modelo de IA" cifrada no servidor, e escolher conexão, modelo e orçamento nos parâmetros.

![Conexão do modelo de IA](docs/telas/conexao-modelo-de-ia.png)

![Parâmetros do assistente](docs/telas/parametros-assistente.png)

**Templates e pacotes**

Galeria de templates, do produto e do tenant, com os datasets que faltam no tenant; aplicar cria o painel e mostra o relatório:

![Templates e pacotes](docs/telas/templates-e-pacotes.png)

A importação de um pacote analisa o arquivo antes de gravar e deixa escolher, por painel, criar, criar cópia, substituir ou ignorar:

![Relatório de importação](docs/telas/relatorio-de-importacao.png)

**Usuários e papéis**

O acesso de quem usa, como o servidor o resolveu, e o que cada papel do ArchBoard permite:

![Usuários e papéis](docs/telas/usuarios-e-papeis.png)

**Painéis, datasets e parâmetros do tenant**

![Lista de painéis](docs/telas/lista-de-paineis.png)

![Datasets](docs/telas/datasets.png)

![Parâmetros do tenant](docs/telas/parametros.png)

## Princípios

- **Dados só pelo servidor.** O navegador pede dados por chave de dataset e nunca envia SQL, URL ou credencial. O núcleo injeta tenant e usuário vindos do servidor e executa em transação somente leitura (ADR-007, RFC-002).
- **Isolamento por tenant**, no armazenamento e na execução, provado por testes com dois tenants e com escopo por usuário, como a carteira do vendedor.
- **Painéis sem script de autor.** As interações usam uma linguagem de expressões própria, sem `eval` (ADR-008).
- **A IA só propõe.** O assistente do designer devolve patches que uma pessoa aplica (ADR-009).
- **O que varia é configuração**, em três níveis: instalação, tenant e painel (ADR-015, RFC-005). As invariantes de segurança não têm parâmetro.
- **Núcleo sem framework.** `archboard-core` depende só do JDK 17 e do Jackson. O Archbase entra só no módulo adaptador (ADR-003, ADR-016).
- **Só licenças permissivas** (MIT, Apache-2.0, BSD), com as exceções do ADR-017, conferidas e registradas em [`THIRD_PARTY.md`](THIRD_PARTY.md).

## Módulos

| Módulo | Conteúdo | Situação |
| --- | --- | --- |
| `archboard-core` | Modelo do painel, datasets (SQL, HTTP, tempo real), escopo, configuração, interfaces de extensão | Publicado |
| `archboard-jpa` | Persistência no schema `archboard` (PostgreSQL 15+) | Publicado |
| `archboard-rest` | API `/api/archboard/v1` | Publicado |
| `archboard-mqtt` | Conector MQTT dos datasets de tempo real, opcional (ADR-025) | Publicado |
| `archboard-assistant` | Implementação padrão do assistente de IA, por API compatível com a da OpenAI (OpenRouter), opcional (ADR-026) | Publicado |
| `archboard-render` | Implementação padrão do desenho do envio agendado, com o Chromium da instalação pelo protocolo de depuração (CDP), opcional (ADR-031) | Publicado a partir da 0.10.0 |
| `archboard-spring-boot-starter` | Autoconfiguração do modo embarcado | Publicado |
| `archboard-archbase` | Adaptadores para o Archbase (Java 25) | Publicado |
| `archboard-server` | Aplicação do modo serviço: a API, a aplicação web `web/archboard-web` (login OIDC com PKCE) e as migrações, com identidade por JWT e incorporação por iframe (ADR-027). Distribuída como imagem, fora do Maven Central | Imagem publicada |
| `@archbase/archboard-react` (npm) | Editor, visualizador, widgets, cliente da API | Publicado |
| `archboard_flutter` (Dart) | Visualizador nativo | Publicado no pub.dev (0.1.0) |

Coordenadas Maven: `tech.integrall.archboard:<módulo>`.

## Modo serviço

Para produtos que não são Java, a imagem traz a API, a aplicação web e as migrações:

```sh
docker pull ghcr.io/integrall-tech/archboard-server:0.8.0
```

Ela precisa de um Postgres e de um provedor OIDC. Variáveis, exemplo com Docker Compose, saúde e incorporação por iframe estão em [docs/referencia/modo-servico.md](docs/referencia/modo-servico.md).

## Documentação

O site de documentação, com guias, diagramas e telas de exemplo, fica em `site/` (Docusaurus, ADR-029). Ainda não é publicado: vai ser juntado ao site do archbase.dev. Para ver localmente: `cd site && npm ci && npm run start`. As telas são geradas por `npm run capturas` em `web/archboard-react`.

## Estrutura do repositório

```
CONSTITUTION.md   princípios e invariantes
docs/             ADRs, RFCs e contrato de telas
openspec/         contexto do projeto e change packages
prototype/        protótipo navegável e dados falsos (contrato de tela)
schema/           JSON Schema do painel e tipos gerados
java/             módulos Maven
web/              archboard-react e a aplicação web do modo serviço
flutter/          archboard_flutter
examples/         aplicação Spring Boot embarcando o starter
site/             site de documentação (Docusaurus)
scripts/          verificações usadas pelo CI
```

## Build

Requisitos: JDK 25 para o build (os módulos da biblioteca compilam com `--release 17`), Maven 3.9+ e Docker para os testes com Testcontainers.

```sh
mvn -f java/pom.xml verify                 # build e testes
mvn -f java/pom.xml -Plicencas verify      # auditoria de licenças (ADR-010, ADR-017)
```

O build falha se `archboard-core` depender de Spring, de Archbase ou de outra biblioteca além do Jackson, e se `jpa`, `rest` ou o starter dependerem de Archbase.

## Como contribuir

O projeto segue Spec-Driven Development. Antes de qualquer código, leia [`CONSTITUTION.md`](CONSTITUTION.md) e [`CLAUDE.md`](CLAUDE.md).

1. Só se implementa o que está num change package de `openspec/changes/`. Se faltar algo, a especificação muda primeiro.
2. Decisão de arquitetura nova vira ADR numerado em `docs/adr/`.
3. Tela nova ou alterada começa pelo protótipo e pelo contrato de telas.
4. Fluxo de branches `feature/*` → `develop` → `main`, só por pull request com o CI verde. Um branch por grupo de tarefas do change package.
5. Dependência nova só entra com o LICENSE conferido e registrado em `THIRD_PARTY.md`.
6. Documentos, commits e comentários em português.

## Especificação

### Ordem de leitura

1. [`CONSTITUTION.md`](CONSTITUTION.md).
2. [ADR-001 a ADR-019](docs/adr/).
3. [RFC-001](docs/rfc/RFC-001-arquitetura-e-modos-de-execucao.md) (arquitetura) e [RFC-002](docs/rfc/RFC-002-dados-e-seguranca.md) (dados e segurança).
4. [RFC-005](docs/rfc/RFC-005-configuracao.md), para ver o que é parâmetro.
5. O protótipo, [`prototype/index.html`](prototype/index.html), aberto no navegador.
6. [`openspec/project.md`](openspec/project.md) e os pacotes, na ordem.

### Change packages

| Ordem | Pacote | Entrega | Situação |
| --- | --- | --- | --- |
| 1 | `add-core-foundation` | Núcleo, modelo, datasets `sql`, `provider` e `static`, escopo, catálogo de parâmetros | Concluído (Java 0.2.0) |
| 2 | `add-viewer-and-widgets` | Pacote React, visualizador em grade, catálogo de widgets | Concluído |
| 3 | `add-grid-designer` | Designer em grade, filtros, versões, publicação, tela de parâmetros | Concluído (React 0.2.2) |
| 4 | `add-free-canvas` | Canvas livre, telão, link de exibição | Concluído (Java e React 0.3.0) |
| 5 | `add-http-and-stream-datasets` | Datasets HTTP, WebSocket e MQTT | Concluído (Java e React 0.4.0) |
| 6 | `add-blueprint` | Interações por blueprint e linguagem de expressões | Concluído (Java e React 0.5.0) |
| 7 | `add-design-assistant` | Assistente de IA no designer | Concluído (Java e React 0.6.0) |
| 8 | `add-templates-packages-server` | Templates, pacotes e modo serviço | Concluído (Java e React 0.7.0, imagem `server-v0.7.0`; Java e imagem 0.8.0 com Jetty e Archbase 4.1.1, ADR-030) |
| 9 | `add-flutter-renderer` | Visualizador nativo em Flutter | Concluído (`archboard_flutter` 0.1.0 no pub.dev) |

### Decisões principais

| Tema | Decisão | Onde |
| --- | --- | --- |
| Construir ou adotar | Produto próprio sobre bibliotecas permissivas | ADR-001 |
| Modos de entrega | Um núcleo; starter embarcado e serviço | ADR-002 |
| Archbase | Fora do núcleo, num módulo adaptador | ADR-003 |
| Layout | Grade responsiva e canvas livre, um catálogo de widgets | ADR-004 |
| Dados | Sempre por dataset no servidor | ADR-007 |
| Interações | Linguagem de expressões própria em TypeScript, Java e Dart | ADR-008 |
| Tempo real | Ponte no servidor, transporte configurável (padrão SSE) | ADR-011 |
| Formato | Painel versionado, com migrações | ADR-012 |
| Flutter | Visualizador nativo na v1; editor só na web | ADR-014 |
| Pontos variáveis | Parâmetros em três níveis | ADR-015, RFC-005 |
| Validação no núcleo | Analisador léxico de SQL e validador de painel próprios | ADR-016 |
| Licenças do backend | Exceções só para APIs Jakarta, testes e `examples/` | ADR-017 |
| Publicação | Por tag de cada parte, no Maven Central e no npm | ADR-019 |
| Licenças de ferramentas de build | Também copyleft fraco e PSF, só no build, fora de artefato | ADR-018 |
| Chamadas de saída | HTTP e WebSocket no núcleo, MQTT em módulo opcional; hosts permitidos e bloqueio de endereços privados | ADR-025 |
| Fora da v1 | 3D, vídeo ao vivo, GIS, PDF, SQL livre do usuário final | ADR-006 |

### Tarefas em aberto que não são decisão

- Teste de integração do react-grid-layout com React 19 e Mantine em execução (pacote 2).
- Teste de carga do tempo real com 200 espectadores, para validar o padrão SSE (pacote 5).

## Licença

[Apache License 2.0](LICENSE). Copyright 2026 IntegrAllTech; ver [`NOTICE`](NOTICE). As dependências de terceiros e suas licenças estão em [`THIRD_PARTY.md`](THIRD_PARTY.md).
