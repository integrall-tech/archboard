---
title: O documento do painel
---

# O documento do painel

Um painel é um documento JSON validado por um JSON Schema versionado (`schemaVersion`). O mesmo documento é lido pelo editor, pelo visualizador web, pelo núcleo Java e, depois, pelo visualizador Flutter.

```json
{
  "schemaVersion": 1,
  "name": "Vendas do mês",
  "layout": { "mode": "grid", "columns": 24, "rowHeight": 16, "gap": 8 },
  "variables": [{ "key": "filial", "type": "text" }],
  "widgets": [
    {
      "id": "kpi-faturamento",
      "type": "kpi-card",
      "typeVersion": 1,
      "placement": { "lg": { "x": 0, "y": 0, "w": 6, "h": 3 } },
      "props": { "title": "Faturamento", "format": "currency" },
      "data": { "dataset": "vendas.total", "params": { "filial": "{{filial}}" } }
    }
  ]
}
```

## Partes

- **Layout:** `grid` (24 colunas responsivas, com posição por breakpoint) ou `canvas` (tela de tamanho fixo, posição em pixels, para telão).
- **Widgets:** tipo, versão do tipo, posição, propriedades, estilo e dados (dataset, parâmetros e o mapeamento dos campos para os papéis do widget).
- **Variáveis:** valores do painel, como período ou filial, usados nos parâmetros dos datasets e nos filtros.
- **Blueprint:** o grafo de interações (eventos, condições, variáveis, popups, temporizadores).

## Ciclo de vida

```mermaid
stateDiagram-v2
  [*] --> Rascunho: criar ou aplicar template
  Rascunho --> Rascunho: editar (gravação automática)
  Rascunho --> Versao: salvar versão nomeada
  Versao --> Rascunho: restaurar
  Rascunho --> Publicado: publicar (com destino)
  Publicado --> Rascunho: reverter para a publicação
  Publicado --> Publicado: nova publicação
```

O rascunho é gravado com controle de concorrência: se outra pessoa gravou antes, o editor avisa e não sobrescreve. A publicação é uma cópia imutável; editar o rascunho não muda o que os leitores veem.
