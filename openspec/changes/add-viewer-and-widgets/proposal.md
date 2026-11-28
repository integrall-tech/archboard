# Change: Visualizador e catálogo de widgets

## Why

Com o núcleo servindo painéis e dados, falta mostrá-los. O visualizador e o contrato de widget vêm antes do designer porque o designer é construído sobre eles.

## What Changes

- Cria o pacote npm `archboard-react` com `ArchBoardProvider` e `DashboardViewer`.
- Define o contrato `WidgetDefinition` e o registro de widgets.
- Implementa o modo de layout em grade no visualizador.
- Implementa os widgets de indicadores, gráficos, tabelas, conteúdo e estrutura.
- Implementa temas claro e escuro, paletas e atualização automática.
- Implementa variáveis globais vindas do hospedeiro e da URL.

## Impact

- Specs novas: `viewer`.
- Referências: ADR-004, ADR-010; RFC-003.
- Saída verificável: o painel fixo da fase 1 exibido numa aplicação React de exemplo, em computador e celular, nos dois temas.
