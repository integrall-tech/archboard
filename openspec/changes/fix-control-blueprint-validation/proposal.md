# Change: Validação da publicação aceita controle sem variável que aciona o blueprint

## Why

O botão (`button`) tem dois usos, e o widget implementa os dois [confirmado: `widgets/controles/controles.tsx`]:
- com variável, grava o valor fixo;
- sem variável, só emite `click` para o blueprint.

Já a validação antes de publicar (`editor/validacao.ts`) exige variável em todo controle e acusa "Escolha a variável do controle" [confirmado]. Assim, um botão que só navega pelo blueprint não publica pelo editor. O núcleo Java aceita o mesmo painel [confirmado: a publicação pela API passou].

O defeito apareceu no VendaX Cargo, no roteiro de navegador do pacote `add-cargo-paineis-archboard` (13/12/2026). O template "Docas e expedição do CD" tem dois botões ligados a nós `navigate`, e a publicação pelo editor dá dois problemas. Escolher uma variável não resolve: o botão passa a gravar o valor e deixa de navegar.

## What Changes

- Controle sem variável passa na validação quando um evento dele é a origem de uma ligação do blueprint (por exemplo, `click` do botão ligado a `navigate`).
- Controle sem variável e sem ligação continua acusado como controle sem variável, porque não faz nada no painel.
- O controle com variável não muda: a variável tem de existir no painel.

## Impact

- Specs: `designer` (requisito novo "Controle que aciona o blueprint").
- Código: `web/archboard-react` (`src/editor/validacao.ts` e teste). Sem mudança no núcleo Java nem no Flutter.
- Publicação: `@archbase/archboard-react` 0.7.2, para o VendaX Delivery e o Cargo adotarem.
