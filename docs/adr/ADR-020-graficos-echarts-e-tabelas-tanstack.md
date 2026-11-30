# ADR-020 — Gráficos em ECharts e tabelas em TanStack Table

- **Status:** Aceito
- **Data:** 2026-11-30
- **Decisor:** Edson Martins
- **Substitui em parte:** ADR-010 (linhas de gráficos, tabelas e mapa coroplético)

## Contexto

O ADR-010 escolheu VChart 2.2.2 e VTable 1.26.9 (VisActor) conferindo a licença dos pacotes de topo. Ao começar o grupo 4 do pacote `add-viewer-and-widgets`, a árvore completa de produção foi instalada e conferida em 30/11/2026. [confirmado]

| Problema | Pacote | Chega por |
| --- | --- | --- |
| MPL-2.0 | `@resvg/resvg-js` 2.4.1, binário nativo | dependência comum (não opcional) de `@visactor/vrender-kits`, usada por VChart e VTable |
| ISC, fora da lista permitida | `d3-hierarchy`, `geobuf`, `geojson-dissolve`, `geojson-linestring-dissolve`, `inherits`, `simple-statistics`, `topojson-client`, `topojson-server` | `@visactor/vdataset`, do VChart |
| Unlicense | `text-encoding` 0.6.4 | `shapefile`, via `geobuf` |
| Dupla licença MPL-2.0 ou Apache-2.0 | `dompurify` 3.4.17 | VTable |
| Exige React ^18.2 | `react-reconciler` 0.29.0 | `@visactor/react-vtable`; `npm ls` falha com React 19 |
| Sem arquivo de licença no tarball | os 15 pacotes `@visactor/*` e `cssfontparser` 1.2.1 | VChart e VTable |

Manter o VisActor exigiria abrir exceções à política de licenças (CONSTITUTION, ADR-010) e escrever um invólucro React próprio para o VTable.

## Decisão

| Função | Pacote | Versão conferida | Licença | Dependências de produção |
| --- | --- | --- | --- | --- |
| Gráficos | `echarts` | 6.1.0 | Apache-2.0 | `zrender` 6.1.0 (BSD-3-Clause), `tslib` 2.3.0 (0BSD) |
| Tabelas | `@tanstack/react-table` | 9.3.1 | MIT | `@tanstack/table-core`, `@tanstack/react-store`, `@tanstack/store` (MIT) |
| Mapa coroplético | ECharts com GeoJSON registrado por `registerMap` (ADR-015) | — | Apache-2.0 | — |

Versões e licenças declaradas conferidas no registro npm em 30/11/2026 [confirmado]. O arquivo LICENSE de cada pacote é conferido ao entrar no `package.json` e registrado em `THIRD_PARTY.md`, como manda o ADR-010.

Regras:

1. **Gráficos** usam ECharts pelo `echarts/core`, registrando só os gráficos e componentes usados, sem invólucro React de terceiros. O widget cria e descarta a instância no próprio ciclo de vida.
2. **Tabelas** usam a TanStack Table só para o modelo (ordenação, paginação, colunas); o desenho é feito com componentes Mantine. A tabela herda assim o tema do hospedeiro.
3. **Tema.** O pacote deriva dos tokens Mantine do hospedeiro um tema de ECharts e um conjunto de tokens de tabela (RFC-003, seção 6). O esquema e a paleta do painel entram nos dois.
4. O ECharts, o `zrender` e o `tslib` ficam de fora do bundle do pacote (dependências), como o `react-grid-layout`: o hospedeiro os instala e deduplica.

## Consequências

- Nenhuma exceção de licença é necessária: a árvore de produção fica em Apache-2.0, BSD-3-Clause, 0BSD e MIT.
- O ADR-010 continua valendo para React, Mantine, grade, editor de nós, canvas livre e linguagem de expressões. A frase "um sistema de tema só" passa a valer para ECharts e Mantine.
- O mapa coroplético registra o GeoJSON no ECharts; os recortes continuam sendo os do ADR-015.
- O ECharts tem renderizador SVG sem DOM (`ssr: true`), o que permite testar o tema e os gráficos fora do navegador. [confirmado na documentação do ECharts 5.3 em diante; conferido no teste do grupo 4]
- A conferência de licença passa a ser feita na árvore completa instalada, não só no pacote de topo, antes de propor uma biblioteca num ADR.
- O `scripts/verificar-licencas-npm.mjs --producao` passou a resolver cada dependência pelo caminho de instalação, como o Node. Antes ele procurava só `node_modules/<nome>` e não conferia versões aninhadas, como o `tslib` 2.3.0 do ECharts.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Manter VChart e VTable com exceções para ISC, Unlicense e MPL-2.0 | Muda a política de licenças por uma biblioteca; MPL-2.0 é copyleft; o `react-vtable` não funciona com React 19 |
| VTable sem o invólucro React | Resolve o React 19, mas não as licenças do `vrender-kits` |
| Recharts ou Nivo | Construídos sobre D3, com pacotes ISC na árvore |
