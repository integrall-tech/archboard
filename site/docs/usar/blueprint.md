---
title: Interações com blueprint
---

# Interações com blueprint

O blueprint é um grafo de nós ligados por portas: um evento de um widget dispara condições, transformações, variáveis, popups, temporizadores e navegação. Serve para interações sem código, como "clicar num vendedor do ranking filtra o resto do painel".

![Editor de blueprint](/img/telas/editor-blueprint.png)

```mermaid
flowchart LR
  R["ranking-vendedores<br/>(Item selecionado)"] --> C{"Condição<br/>valor.value == variaveis.vendedor"}
  C -->|verdadeiro| P["Popup<br/>detalhe.vendedor"]
  C -->|falso| V["Variável global<br/>vendedor = valor.value"]
  T["Temporizador<br/>a cada 60 s"] --> K["kpi-faturamento<br/>(recarregar)"]
```

## Nós

Condição, Transformar, Variável global, Temporizador, Visibilidade, Popup, Navegar, Tempo real e os próprios widgets do painel, com as portas de entrada e saída que cada tipo declara.

## Expressões

As condições e transformações usam uma linguagem de expressões própria, restrita: sem acesso ao navegador, com limites de profundidade, de operações e de tamanho de lista. A mesma linguagem tem interpretadores em TypeScript e em Java, conferidos por uma suíte de conformidade comum. O editor valida o grafo ao salvar: ciclos sem temporizador, portas inexistentes e nós órfãos são apontados antes de publicar.
