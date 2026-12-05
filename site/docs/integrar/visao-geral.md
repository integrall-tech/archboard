---
title: Como escolher o modo
---

# Como escolher o modo

```mermaid
flowchart TD
  A{O produto é Java<br/>com Spring Boot?} -->|sim| B[Modo embarcado<br/>archboard-spring-boot-starter]
  A -->|não| C[Modo serviço<br/>imagem archboard-server]
  B --> D{As telas do produto<br/>são React?}
  D -->|sim| E["Componentes do pacote<br/>@archbase/archboard-react"]
  D -->|não| F[Página do ArchBoard<br/>ou incorporação por iframe]
  C --> G{Mostrar painéis<br/>dentro do produto?}
  G -->|sim| H[Incorporação por iframe<br/>com token curto]
  G -->|não| I[Aplicação web do ArchBoard<br/>com login OIDC]
```

| | Embarcado | Serviço |
| --- | --- | --- |
| Banco | O do produto, no schema `archboard` | Um Postgres para o ArchBoard |
| Identidade | `ScopeResolver` que o produto escreve | JWT de um provedor OIDC |
| Datasets do produto | `DatasetProvider` em Java, no mesmo processo | SQL, HTTP ou tempo real |
| Atualização | Nova versão do starter no build do produto | Nova imagem |

Nos dois modos, a API, os papéis, os parâmetros e o formato dos painéis são os mesmos: uma suíte de testes única confere isso.

- [Embarcar o starter](./embarcar-o-starter.md)
- [Modo serviço](./modo-servico.md)
- [Incorporação por iframe](./incorporacao-por-iframe.md)
