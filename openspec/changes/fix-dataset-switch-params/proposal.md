# Change: Trocar o dataset do widget sem perder os parâmetros

## Why

Na aba Dados, escolher outro dataset troca `params` inteiro pelos iniciais: só fica o parâmetro que tem variável global de mesmo nome [confirmado: `web/archboard-react/src/editor/AbaDados.tsx`, `choose`]. Ao mesmo tempo, o campo de texto guarda o valor antigo, porque é não controlado (`defaultValue`) e a sua chave é só o nome do parâmetro [confirmado: `CampoParametro`]. O autor vê `{{ano.inicio}}` escrito, o documento não tem o valor, e o widget responde "Informe o parâmetro de.". Só redigitar cada campo recupera.

A troca também liga sozinha os papéis opcionais que o autor tinha deixado vazios, como a série de um gráfico.

Achado no ensaio do VendaX Cockpit com a API real (28/12/2026): duplicar um gráfico e trocar o indicador, com 67 datasets que têm os mesmos parâmetros `de`, `ate` e `dimensoes` [confirmado].

## What Changes

- Trocar o dataset mantém o valor do parâmetro de mesmo nome e mesmo tipo, desde que ele caiba nas opções declaradas pelo novo dataset. Os demais voltam ao valor inicial de hoje.
- O papel mantém o campo de mesmo nome quando ele existe no novo dataset. Papel obrigatório sem campo recebe o primeiro compatível, como hoje; papel opcional vazio continua vazio.
- O campo de texto do parâmetro sempre mostra o valor do documento, inclusive depois de desfazer.

Escolher o primeiro dataset de um widget novo não muda. Sem parâmetro novo no catálogo: é comportamento do editor, não varia por tenant.

## Impact

- Specs: `designer` (requisito novo "Troca de dataset").
- Código: `web/archboard-react` (`src/editor/AbaDados.tsx`, `src/editor/compatibilidade.ts` e testes). Sem mudança no núcleo Java nem no Flutter.
- Publicação: próxima versão de correção do `@archbase/archboard-react`, com a confirmação do decisor.
