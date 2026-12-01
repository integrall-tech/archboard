# Change: Número da publicação ativa na lista de painéis

## Why

O protótipo mostra o estado do painel como "Publicado · v3" na lista de painéis, e a comparação automática com o protótipo (tarefa 8.2 do `add-grid-designer`) encontrou a lista mostrando só "Publicado": o resumo de `GET /dashboards` não traz o número da publicação ativa.

## What Changes

- O item de `GET /dashboards` passa a trazer `activeReleaseNumber`, o número da publicação ativa, ou nulo se nunca publicado (ADR-023, item 3).
- A lista de painéis mostra "Publicado · v<número>", e a comparação com o protótipo passa a conferir o estado.

## Impact

- Specs: `dashboard-model` (requisito "Resumo com modo e destino"), `designer` (cenário do estado na lista).
- Código: `DashboardListing` e `DashboardService.listing` no núcleo; `Views.summary` no `archboard-rest`; tipo `DashboardSummary` e `DashboardList` no `archboard-react`.
- Campo novo e opcional na resposta: clientes antigos não quebram.
