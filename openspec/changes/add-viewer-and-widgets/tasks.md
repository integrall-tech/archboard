# Tasks: add-viewer-and-widgets

## 1. Pacote

- [x] 1.1 Criar o pacote `archboard-react` com build de biblioteca e tipos
- [x] 1.2 Spike: react-grid-layout 2.3.x com React 19 e Mantine; registrar resultado no ADR-010
- [x] 1.3 `ArchBoardProvider`: URL base, token, tema, idioma, widgets
- [x] 1.4 Cliente da API com tratamento de `problem+json`
- [x] 1.5 Infraestrutura de i18n com pt-BR, en-US e es

## 2. Contrato e registro

- [x] 2.1 Tipos `WidgetDefinition`, `WidgetRenderProps`, `DataContract`, `ConfigSchema`
- [x] 2.2 Registro de widgets por instância de provider
- [x] 2.3 Invólucro de widget com estados de carregamento, vazio e erro, e limite de erro por widget

## 3. Visualizador

- [x] 3.1 Renderização em grade por breakpoint
- [x] 3.2 Resolução de variáveis e parâmetros `{{chave}}`
- [x] 3.3 Agendador de dados: uma chamada por (dataset, parâmetros), compartilhada entre widgets
- [x] 3.4 Atualização automática, pausada com a aba oculta
- [x] 3.5 Recusa de `schemaVersion` maior que a conhecida, com mensagem
- [x] 3.6 Valores de período (objeto, mês e presets) e origem das variáveis com precedência e URL `v.<chave>`
- [x] 3.7 Barra de filtros com um controle por filtro, conforme o tipo e as `options` da variável

## 4. Tema

- [x] 4.1 Tema do ECharts e tokens de tabela derivados dos tokens Mantine (ADR-020)
- [x] 4.2 Paletas categóricas e esquema claro, escuro e herdado

## 5. Widgets

- [x] 5.1 Convenções comuns (RFC-003, seção 4.1): ligação dos campos, formato de números, agregação, título, evento `select`, acessibilidade e conteúdo com `data-testid` igual ao id
- [x] 5.2 Indicadores: `kpi-card`, `counter`, `gauge`, `ring-progress`
- [x] 5.3 Gráficos: `line`, `area`, `column`, `bar`, `stacked`, `grouped`, `pie`, `donut`, `radar`, `scatter`, `funnel`, `combo`
- [x] 5.4 Tabelas: `data-table`, `ranking`, `pivot`
- [x] 5.5 Conteúdo: `rich-text` com Markdown restrito, `date-time`, `marquee`
- [ ] 5.6 Mapa `choropleth-br`: UF embutido da malha do IBGE (licença dos dados conferida) e municípios pela propriedade `geojson` do provider

`image` e `iframe` passaram ao `add-templates-packages-server`; `tabs`, `container`, `group` e `carousel`, ao `add-grid-designer` (decisão de 30/11/2026).

## 6. Testes

- [ ] 6.1 Teste visual por widget nos dois temas
- [ ] 6.2 E2E do visualizador com os dados de `prototype/fixtures.json`
- [ ] 6.3 Teste de acessibilidade: teclado e contraste
