---
title: Publicação e telão
---

# Publicação e telão

Publicar cria uma cópia imutável do rascunho, validada (datasets existentes, campos ligados, origens de iframe permitidas, blueprint sem órfãos). Cada publicação tem destinos: papéis, usuários ou **slots**, que são lugares do produto (por exemplo, `home.gestor`) onde o produto pede "o painel deste slot para este usuário".

```mermaid
flowchart LR
  R[Rascunho] -->|publicar| V[Validação]
  V --> P[Publicação vN]
  P --> D1[Papéis]
  P --> D2[Usuários]
  P --> D3[Slots do produto]
  P --> L[Links de telão]
```

## Telão

O canvas livre escala para caber na tela, com relógio, títulos e molduras próprios de telão. Os dados de tempo real atualizam os widgets sem recarregar.

![Telão](/img/telas/telao.png)

Para uma TV sem login, quem publica cria um **link de exibição**: um token com validade, ligado a uma publicação e a atributos de escopo fixos, que pode ser revogado a qualquer momento. O token vai no fragmento do endereço, fora dos logs do servidor.
