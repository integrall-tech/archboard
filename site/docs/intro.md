---
slug: /
sidebar_position: 1
title: O que é o ArchBoard
---

# ArchBoard

O ArchBoard é o editor e visualizador de painéis de indicadores da IntegrAllTech, **multi-tenant desde a base**. Quem monta painéis arrasta widgets, liga cada um a um dataset e publica para papéis, usuários ou slots do produto; quem vê recebe só os dados do próprio escopo.

![Painel publicado no visualizador](/img/telas/visualizador.png)

## Duas formas de usar

O mesmo núcleo chega de duas formas, com a mesma API `/api/archboard/v1`:

| | Embarcado | Modo serviço |
| --- | --- | --- |
| Para quem | Produtos Java (Spring Boot), como o VendaX | Produtos em qualquer linguagem |
| Como entra | Starter Maven `archboard-spring-boot-starter` | Imagem `ghcr.io/integrall-tech/archboard-server` |
| Identidade | `ScopeResolver` do produto | JWT de um provedor OIDC |
| Telas | Componentes do pacote `@archbase/archboard-react` dentro do produto | Aplicação web própria, ou iframe com token curto |

```mermaid
flowchart LR
  subgraph Produto Java
    P1[Telas do produto] --> R1["@archbase/archboard-react"]
    R1 --> S1["archboard-spring-boot-starter<br/>(dentro do produto)"]
  end
  subgraph Produto em outra linguagem
    P2[Página do produto] -->|iframe com token curto| W2[Aplicação web do ArchBoard]
  end
  W2 --> S2["archboard-server<br/>(imagem Docker)"]
  S1 --> N[(Núcleo ArchBoard)]
  S2 --> N
  N --> DB[(PostgreSQL<br/>schema archboard)]
  N --> F[(Fontes de dados<br/>SQL, HTTP, tempo real)]
```

## O que dá para fazer

- **Montar painéis** em grade responsiva ou em canvas livre para telão, com 37 tipos de widget: indicadores, gráficos, tabelas, conteúdo, controles, estrutura, telão e mapa.
- **Ligar dados** de SQL, HTTP, provider do produto, linhas fixas ou tempo real (SSE, MQTT), sempre filtrados pelo escopo de quem vê.
- **Criar interações** sem programar, pelo blueprint: um clique num ranking filtra o resto do painel.
- **Pedir ao assistente de IA**: ele propõe alterações como rascunho, e nada entra sem o autor aceitar.
- **Publicar** para papéis, usuários ou slots, com versões, links de telão e incorporação em outros sistemas.
- **Reaproveitar** com templates e levar painéis entre ambientes com pacotes.

## Por onde começar

- Vai **montar painéis**? Comece pelos [conceitos](./conceitos/arquitetura.md) e pelo [editor](./usar/editor.md).
- Vai **integrar a um produto**? Veja [como escolher o modo](./integrar/visao-geral.md).
- Quer saber o que mudou? Veja as [novidades](./novidades.md).
