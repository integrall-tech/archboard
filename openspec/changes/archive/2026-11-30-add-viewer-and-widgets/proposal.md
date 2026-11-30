# Change: Visualizador e catálogo de widgets

## Why

Com o núcleo servindo painéis e dados, falta mostrá-los. O visualizador e o contrato de widget vêm antes do designer porque o designer é construído sobre eles.

## What Changes

- Cria o pacote npm `archboard-react` com `ArchBoardProvider` e `DashboardViewer`.
- Define o contrato `WidgetDefinition` e o registro de widgets.
- Implementa o modo de layout em grade no visualizador.
- Implementa os widgets de indicadores, gráficos, tabelas, conteúdo e mapa, com as convenções da RFC-003, seção 4.1. `image` e `iframe` passam ao `add-templates-packages-server`, e os widgets de estrutura, ao `add-grid-designer`.
- Implementa temas claro e escuro, paletas e atualização automática. As paletas embutidas são quatro, e as do tenant chegam pelo provider. Gráficos em ECharts e tabelas em TanStack Table, com o tema derivado do Mantine (ADR-020).
- Implementa variáveis globais vindas do hospedeiro e da URL, com precedência definida e valores de período por objeto, mês ou preset.
- Implementa a barra de filtros do visualizador, com opções fixas declaradas na variável. Opções vindas de dataset ficam para outro pacote, porque exigem mudança na RFC-002 e no núcleo.

## Impact

- Specs novas: `viewer`, `widgets`.
- Referências: ADR-004, ADR-010, ADR-020; RFC-003; RFC-004, seções 1.1 e 1.2.
- Saída verificável: o painel fixo da fase 1 exibido numa aplicação React de exemplo, em computador e celular, nos dois temas.
