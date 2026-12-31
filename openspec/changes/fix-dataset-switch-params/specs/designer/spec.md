## ADDED Requirements

### Requirement: Troca de dataset

Ao trocar o dataset de um widget, a aba de dados SHALL manter o valor de cada parâmetro de mesmo nome e mesmo tipo que caiba nas opções do novo dataset, e o campo de cada papel que exista nele. Papel opcional vazio MUST continuar vazio. O campo do parâmetro MUST mostrar o valor que está no documento.

#### Scenario: Mesmo parâmetro

- **WHEN** o widget usa `faturamento` com `de` igual a `{{ano.inicio}}` e o autor escolhe `clientes`, que também tem `de` do tipo `date`
- **THEN** o documento continua com `de` igual a `{{ano.inicio}}`, e o widget exibe os dados sem o autor redigitar nada

#### Scenario: Parâmetro que não vale mais

- **WHEN** o novo dataset não tem o parâmetro, ou o tem com outro tipo ou com opções que não incluem o valor
- **THEN** o valor sai do documento, e o campo não mostra o valor antigo

#### Scenario: Série vazia

- **WHEN** o gráfico está sem série e o autor troca o dataset por um que tem outra dimensão
- **THEN** a série continua vazia
