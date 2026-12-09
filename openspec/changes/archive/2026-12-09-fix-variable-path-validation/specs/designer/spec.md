## ADDED Requirements

### Requirement: Parâmetro com a parte de um período

A validação antes de publicar SHALL aceitar, num parâmetro de widget, a referência `{{<variável>.inicio}}` ou `{{<variável>.fim}}` quando `<variável>` é uma variável `dateRange` do painel, como o visualizador a resolve. Qualquer outro caminho MUST ser acusado como variável inexistente.

#### Scenario: Início e fim do período

- **WHEN** o painel tem a variável `periodo` do tipo `dateRange` e um widget passa `de: "{{periodo.inicio}}"` e `ate: "{{periodo.fim}}"`
- **THEN** a publicação não acusa variável inexistente nesse widget

#### Scenario: Caminho que não existe

- **WHEN** um widget passa `"{{periodo.meio}}"`, ou `"{{filial.codigo}}"` com `filial` do tipo `string`
- **THEN** a publicação acusa a variável inexistente com o caminho escrito, e o problema leva ao widget
