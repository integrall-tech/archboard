# Change: Acabamentos pedidos pelos hospedeiros (datas na tabela, variáveis no editor e slots na publicação)

## Why

Os roteiros de navegador do VendaX Delivery e do VendaX Cargo (12 e 13/12/2026) mostraram três pontos que quem usa o painel vê primeiro:

- **Datas cruas na tabela.** O `data-table` só formata números [confirmado: `widgets/tabelas/comum.ts`]. Um campo de data e hora aparece como `2026-12-14T01:24:44.064834Z`, embora a resposta de `/data` traga o tipo do campo (`datetime`) [confirmado: `WidgetDataField.type`].
- **Editor sem dados quando a variável vem do hospedeiro.** O `DashboardViewer` recebe `variables`; o `DashboardEditor`, não [confirmado]. No Cargo, o CD é escolhido na tela, fora do painel. No editor não há CD, e todos os widgets mostram "Informe o parâmetro cd".
- **Slot sem sugestão.** O diálogo de publicação só sugere o que vem do `TargetDirectory`. Os slots de `publish.slots` já chegam ao editor em `/settings/effective` [confirmado: ADR-023, adendo], mas o diálogo não os oferece, e quem publica tem de saber o nome de cor.

## What Changes

- `data-table`: célula de campo `date` ou `datetime` sai como data, ou data e hora, no idioma do provider. O evento `select` continua com o valor original.
- `DashboardEditor`: propriedade `variables`, com a mesma precedência do visualizador (acima do padrão do painel), valendo na área de edição e na pré-visualização. Os valores não entram no rascunho.
- Diálogo de publicação: o campo de slot sugere os do `TargetDirectory` e os de `publish.slots`.

## Impact

- Specs: `widgets` (requisito novo "Datas nas tabelas") e `designer` (requisito novo "Variáveis do hospedeiro no editor"; "Destinos da publicação" alterado).
- Código: `web/archboard-react` e, só para as datas, `flutter/archboard_flutter`. Sem mudança no núcleo Java, no formato do painel nem no catálogo de parâmetros (RFC-005).
- Compatibilidade: `variables` é opcional. Uma tabela já publicada com campo de data passa a mostrar a data formatada.
- Publicação: `@archbase/archboard-react` 0.8.0, com a confirmação do decisor. O Flutter entra na próxima versão dele.
