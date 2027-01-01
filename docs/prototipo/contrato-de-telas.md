# Contrato de telas

O protótipo `prototype/index.html` é o contrato de tela do editor e do visualizador. A implementação usa os mesmos identificadores e os mesmos dados falsos, e os testes E2E comparam protótipo e construído tela a tela.

## Regras

1. Cada tela construída tem o mesmo `data-screen` do protótipo.
2. Cada região listada abaixo existe na tela construída com o mesmo `data-testid`.
3. Os testes E2E carregam `prototype/fixtures.json` como resposta dos datasets e conferem os mesmos valores exibidos no protótipo.
4. Mudança de tela começa pelo protótipo: altera-se o protótipo e este contrato, e só depois o código.
5. As telas `viewer` e `display` valem também para o app Flutter (pacote `add-flutter-renderer`), com os mesmos dados falsos. O protótipo simula comportamento. O que está marcado como "simulado" na tabela é especificado pelos pacotes OpenSpec, não pelo protótipo.

## Telas

| `data-screen` | Rota no protótipo | Change package | Regiões obrigatórias (`data-testid`) |
| --- | --- | --- | --- |
| `dashboards-list` | `#paineis` | add-grid-designer | `dashboards-table`, `new-dashboard`, `new-dialog` |
| `designer-grid` | `#designer` | add-grid-designer | `designer-header`, `dashboard-name`, `undo`, `left-panel`, `layers`, `canvas-grid`, `right-panel`, `designer-footer`, `open-publish`, `open-assistant`, `widget-{id}` |
| `designer-canvas` | `#canvas` | add-free-canvas | `canvas-header`, `canvas-layers`, `canvas-stage`, `canvas-props`, `prop-x`, `prop-y`, `widget-{id}` |
| `blueprint` | `#blueprint` | add-blueprint | `blueprint-canvas`, `blueprint-props`, `node-{id}` |
| `datasets` | `#dados` | add-grid-designer; add-http-and-stream-datasets | `datasets-table`, `dataset-detail`, `connections-table` |
| `templates` | `#modelos` | add-templates-packages-server | `template-cards`, `open-import`, `import-report` |
| `viewer` | `#visualizador` | add-viewer-and-widgets | `viewer-filters`, `viewer-grid`, `widget-{id}` |
| `display` | `#telao` | add-free-canvas | `display-stage`, `widget-{id}` |
| `tenant-settings` | `#parametros` | add-grid-designer | `settings-groups`, `setting-{chave}` |
| `users-roles` | — (sem tela no protótipo; ADR-027, item 6) | add-templates-packages-server | `me`, `roles-table` |

Regiões sobrepostas, presentes em mais de uma tela:

| `data-testid` | O que é | Change package |
| --- | --- | --- |
| `publish-dialog` | Diálogo de publicação com validação, destinatários e slot | add-grid-designer |
| `assistant` | Gaveta do assistente de IA | add-design-assistant |
| `draft-accept`, `draft-discard` | Decisão sobre o rascunho da IA | add-design-assistant |
| `import-report` | Relatório de análise de pacote | add-templates-packages-server |
| `template-card`, `template-apply`, `template-report`, `template-open` | Cartão da galeria, aplicar, relatório de datasets presentes e ausentes, abrir o painel criado | add-templates-packages-server |
| `open-templates` | Botão da lista de painéis que abre a galeria (com `onTemplates` do hospedeiro) | add-templates-packages-server |
| `import-dashboards`, `import-choice-{id}`, `import-missing`, `import-migrations`, `import-confirm`, `import-result` | No relatório de importação: painéis com a escolha (criar, cópia, substituir, ignorar), datasets ausentes, migrações, importar e o resultado | add-templates-packages-server |
| `open-export`, `export-dialog`, `export-confirm` | Exportar painéis marcados como pacote ZIP | add-templates-packages-server |
| `save-template`, `save-template-dialog` | Salvar o painel como template do tenant, no editor | add-templates-packages-server |
| `open-schedules`, `schedules-drawer`, `schedules-table`, `schedule-form`, `schedule-history` | Na lista de painéis, "Agendar envio" de um painel publicado, com a gaveta das agendas (lista, formulário de criação e histórico de envios, com o código do erro e o código de detalhe que a página de desenho informou); aparece só com a agenda disponível no tenant (ADR-031 e adendo) | add-scheduled-delivery, complete-scheduled-delivery |

## Conteúdo dos widgets

| `data-testid` | Widget | Dataset | Valor esperado com os dados falsos |
| --- | --- | --- | --- |
| `kpi-faturamento` | Cartão de KPI | `vendas.total` | R$ 1.284.300, ▲ 8,4% |
| `kpi-pedidos` | Cartão de KPI | `vendas.total` | 3.412, ▲ 5,1% |
| `kpi-ticket` | Cartão de KPI | `vendas.total` | R$ 376,41, ▲ 3,1% |
| `kpi-positivacao` | Cartão de KPI | `vendas.total` | 71%, ▼ 1,8 p.p. |
| `chart-por-dia` | Linha | `vendas.por-dia` | 14 pontos, dias 15 a 28, pico de R$ 61 mil |
| `chart-por-familia` | Rosca | `vendas.por-familia` | Bebidas 34%, Frios 23%, Mercearia 21%, Limpeza 12%, Congelados 10% |
| `ranking-vendedores` | Ranking | `vendas.por-vendedor` | 6 linhas, de Ana Prado (R$ 184 mil) a Fábio Lins (R$ 119 mil) |
| `metas-supervisor` | Barras com meta | `metas.supervisor` | Norte 86%, Sul 95%, Oeste 77%, Centro 91% |
| `gauge-meta` | Medidor | `metas.supervisor` | 86,8% da meta de R$ 1.480.000 |
| `barra-meta` | Barra de meta | `metas.supervisor` | 86,8% da meta de R$ 1.480.000, com a marca do esperado em 93% |
| `kpi-ao-vivo` | Contador | `pedidos.ao-vivo` | Começa em 3.412 e cresce com o fluxo |

Conferência dos dados falsos: as famílias somam R$ 1.284.300, o realizado por supervisor soma R$ 1.284.300 e as metas somam R$ 1.480.000.

## O que é simulado no protótipo

| Comportamento | No protótipo | No produto |
| --- | --- | --- |
| Adicionar widget | Clique na biblioteca, entra no fim da grade | Arrastar para a posição |
| Redimensionar na grade | Não existe | Arrastar pelas bordas |
| Mover no canvas | Arrasto com encaixe de 8 px em bordas | Encaixe também em centros e espaçamentos; rotação e redimensionamento |
| Assistente | Resposta fixa a qualquer pedido | Agente com ferramentas (RFC-004) |
| Filtro de filial | Multiplica os valores por um fator | Parâmetro do dataset |
| Fluxo ao vivo | Temporizador local | SSE do servidor (ADR-011) |
| Publicar, importar, exportar | Mensagem de confirmação | Conforme RFC-004 |

## Tema

O protótipo segue o tema claro ou escuro do sistema. As cores e as fontes do protótipo não são contrato: o produto usa o tema Mantine do hospedeiro. O contrato cobre estrutura, regiões, textos e valores.
