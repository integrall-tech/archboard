# Change: Opções de parâmetro declaradas pela fonte e sim/não no designer

## Why

O pedido ArchBoard-001 do VendaX Delivery (21/12/2026), item 6: no designer, todo parâmetro de dataset é um campo de texto [confirmado: `editor/AbaDados.tsx` usa `TextInput` para todos]. Quem monta o painel digita o nome das dimensões, como "cidade, supervisor", e erra a grafia sem aviso até a consulta falhar.

- Os tipos `boolean` e `stringList` já existem (`ParamType`) [confirmado], mas o designer não os distingue.
- O `ParamSpec` não declara os valores aceitos [confirmado: `ParamSpec(name, type, required)`], e por isso o designer não tem o que oferecer.

## What Changes

- `ParamSpec` ganha `options`: lista de valores aceitos, cada um com `value` e `label` opcional. Vale para `string` e `stringList`.
  - Dataset `sql`, `static`, `http` e `stream`: `params[].options` na definição.
  - Dataset em processo: `DatasetContract` declara as opções no `ParamSpec`.
- O núcleo valida: opção vazia, repetida ou em tipo que não a aceita é recusada na definição; valor fora das opções é recusado na chamada de dados com `dataset.param.invalid-option`.
- O catálogo `/datasets` devolve as opções.
- Designer, aba de dados do widget:
  - `string` com opções: lista de escolha única;
  - `stringList` com opções: lista de escolha múltipla, na ordem escolhida;
  - `boolean`: interruptor de sim e não;
  - os demais tipos continuam como hoje;
  - valor que é referência a variável (`{{variavel}}`) continua aparecendo como referência e não é trocado.
- Tela de datasets: a definição mostra as opções de cada parâmetro.

## Impact

- Specs: `data-access` (requisito novo "Opções de parâmetro") e `designer` (requisito novo "Parâmetro pelo tipo").
- Código: `archboard-core` (definição, contrato e validação), `archboard-rest` (catálogo), `web/archboard-react` (aba de dados e tela de datasets). Sem mudança no formato do painel, no catálogo de parâmetros (RFC-005) nem no Flutter.
- Compatibilidade: `options` é opcional. Um painel salvo com valor fora das opções passa a receber `dataset.param.invalid-option` e aparece com o erro no widget, como outro parâmetro inválido.
- Publicação: Java e `@archbase/archboard-react` 0.9.0, com a confirmação do decisor.
- Decisão: ADR-031, item 13.
