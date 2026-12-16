# Change: Sugestão de destino que não cobre o botão de publicar

## Why

No diálogo de publicação, o campo de slot (e os de papel e usuário) é um `Autocomplete` que mostra as sugestões do `TargetDirectory` e de `publish.slots` filtradas pelo texto digitado [confirmado: `web/archboard-react/src/editor/Publicacao.tsx`, `CampoDestino`]. Quando o texto já é igual à única sugestão, a lista continua aberta com essa mesma opção, logo abaixo do campo, por cima do botão "Publicar". O autor precisa clicar na opção, que não muda nada, e só depois em "Publicar".

Achado no ensaio do VendaX Quotation com a API real (15/12/2026): ao digitar `quotation.cotacoes`, a lista com `quotation.cotacoes` ficou sobre o botão [confirmado: captura do ensaio]. Vale para todos os hospedeiros com `publish.slots` ou `TargetDirectory`.

## What Changes

- A lista de sugestões de um campo de destino deixa de mostrar a opção idêntica ao texto do campo (sem diferença de maiúsculas e espaços nas pontas). Com o valor já escolhido ou digitado por inteiro, a lista fica vazia e não abre; as outras sugestões que contêm o texto continuam.
- Vale para os três campos: papel, usuário e slot.

Sem parâmetro novo: é comportamento do diálogo, não varia por tenant.

## Impact

- Specs: `designer` (requisito "Destinos da publicação", cenário novo).
- Código: `web/archboard-react` (`src/editor/Publicacao.tsx` e testes). Sem mudança no núcleo Java nem no Flutter.
- Publicação: `@archbase/archboard-react` 0.8.2, para os hospedeiros adotarem.
