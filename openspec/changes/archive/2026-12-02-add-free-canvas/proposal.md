# Change: Canvas livre (telão)

## Why

Telões de sala de vendas e de eventos pedem composição livre em tamanho fixo, que a grade não oferece.

## What Changes

- Adiciona o modo de layout `canvas` ao modelo, ao visualizador e ao editor.
- Implementa o motor de canvas livre: seleção, arrasto, redimensionamento, rotação, guias, encaixe, alinhamento e distribuição.
- Adiciona grupos, ordem de empilhamento, réguas, zoom e panorâmica.
- Adiciona os widgets de telão: `frame`, `panel-title`, `backdrop`, e o `group`.
- Adiciona a conversão explícita entre modos.
- Adiciona o link de exibição com token de escopo fixo.

## Impact

- Specs novas: `canvas-layout`.
- Referências: ADR-004; RFC-003 (seção 5), RFC-004 (seção 3).
- Contrato de tela: tela `designer-canvas` e `display` do protótipo.
