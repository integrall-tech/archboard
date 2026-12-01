# Change: Ícones da barra do editor, só ícone com dica, substituíveis pelo hospedeiro

## Why

O decisor entregou o conjunto de ícones da marca (`docs/marca/icones`) e pediu que os botões da barra do editor mostrem só o ícone, maior, com dica, e que o hospedeiro do componente React possa trocar os ícones (cada produto usa a própria biblioteca de ícones).

## What Changes

- Botões de ação do cabeçalho do editor só com ícone (36 px, ícone de 24 px), dica com o nome da ação e rótulo acessível igual à dica; a dica aparece no foco do teclado. Filtros mostram a contagem num selo.
- Propriedade `icons` do `ArchBoardProvider`: troca de ícone por nome, com URL de imagem ou elemento React; o que não vier fica com o padrão (RFC-003, seção 5.1).
- Ícones padrão embutidos no pacote como data URI, um por exportação (o build descarta os não usados).

## Impact

- Specs: `designer` (requisitos "Barra do editor com ícones" e "Ícones substituíveis pelo hospedeiro").
- Código: `web/archboard-react` (`src/icones`, `ArchBoardProvider`, cabeçalho do editor, botão de exportar).
- Sem mudança no núcleo Java.
