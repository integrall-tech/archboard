---
title: Editor
---

# Editor

O editor monta o painel arrastando componentes da biblioteca. À esquerda ficam os componentes, as camadas, os datasets e as variáveis; no centro, a área do painel; à direita, as propriedades do widget selecionado ou do painel.

![Editor em grade](/img/telas/editor-grade.png)

## Grade e canvas livre

- **Grade:** 24 colunas responsivas, com uma posição para cada tamanho de tela (computador, tablet, celular). Os tamanhos menores derivam do maior até serem ajustados à mão.
- **Canvas livre:** tela de tamanho fixo (por exemplo, 1920 × 1080), posição em pixels, régua, encaixe e camadas, para telões. Escala para caber na tela de quem vê.

![Editor em canvas livre](/img/telas/editor-canvas.png)

## No dia a dia

- **Gravação automática** do rascunho, com desfazer e refazer.
- **Versões nomeadas** e **histórico** de publicações, com restaurar e reverter.
- **Pré-visualizar** com os dados do rascunho.
- **Exportar PNG** do painel, quando o tenant permite.
- **Salvar como template**, com miniatura gerada a partir da tela.
- **Filtros globais** ligados às variáveis do painel.

```mermaid
flowchart LR
  A[Arrastar componente] --> B[Escolher dataset]
  B --> C[Mapear campos para os papéis do widget]
  C --> D[Ajustar propriedades e estilo]
  D --> E{Validação}
  E -->|ok| F[Publicar]
  E -->|pendência| G[Lista de problemas leva ao widget]
  G --> C
```
