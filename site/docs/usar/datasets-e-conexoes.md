---
title: Datasets e conexões
---

# Datasets e conexões

Um **dataset** é uma consulta com nome (`vendas.por-vendedor`), parâmetros e um contrato de saída: os campos, o tipo e o papel de cada um (dimensão ou medida, com unidade). Os widgets se ligam ao dataset pela chave; a consulta nunca vai ao navegador.

![Datasets e conexões](/img/telas/datasets.png)

## Tipos

| Tipo | De onde vêm os dados |
| --- | --- |
| `sql` | Uma conexão `jdbc` do tenant, com usuário só de leitura |
| `http` | Uma API REST, com hosts permitidos pelo tenant e resposta limitada |
| `provider` | Código do próprio produto (`DatasetProvider`), no modo embarcado |
| `static` | Linhas fixas no próprio dataset, para metas e listas pequenas |
| `stream` | Tempo real por SSE ou MQTT, com o widget atualizado a cada mensagem |

## Escopo nos dados

Cada dataset declara a regra de tenant (`required`, ou `global` para dados iguais para todos) e pode filtrar por atributos do escopo, como a carteira do vendedor. O núcleo aplica o filtro antes de consultar: dois usuários do mesmo painel veem números diferentes, cada um o seu.

```mermaid
flowchart LR
  W[Widget] -->|dataset + parâmetros| S[Núcleo]
  S --> P{Permissão e<br/>widget na publicação}
  P -->|não| X[403]
  P -->|sim| E[Escopo aplicado<br/>tenant e atributos]
  E --> K{Cache}
  K -->|válido| R[Resposta]
  K -->|vencido| Q[Consulta na fonte<br/>com limite de linhas e tempo]
  Q --> R
```

## Conexões

As conexões guardam endereço, usuário e senha, cifrada no servidor e nunca devolvida na API. Os tipos são `jdbc` (bancos de dados), `http`, `websocket` e `mqtt`, para datasets, e `llm`, que guarda a chave do modelo do assistente de IA do tenant e não serve a datasets.
