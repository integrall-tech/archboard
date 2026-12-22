## ADDED Requirements

### Requirement: Parâmetro pelo tipo

A aba de dados do widget SHALL mostrar cada parâmetro do dataset pelo tipo: lista de escolha única para `string` com opções, lista de escolha múltipla para `stringList` com opções, mantendo a ordem escolhida, e interruptor de sim e não para `boolean`. Os demais parâmetros continuam como campo de texto. Valor que é referência a variável MUST continuar como referência, sem ser trocado pelo campo.

#### Scenario: Dimensões escolhidas da lista

- **WHEN** o autor abre a aba de dados de um widget cujo dataset declara `dimensoes` com as opções `cidade` e `supervisor`
- **THEN** o campo oferece as duas opções com os rótulos declarados, e escolher `supervisor` e depois `cidade` grava `["supervisor", "cidade"]` nos parâmetros do widget

#### Scenario: Sim ou não

- **WHEN** o dataset declara o parâmetro `somenteAtivos` do tipo `boolean`
- **THEN** a aba de dados mostra um interruptor, e ligá-lo grava `true`, e não o texto "true"

#### Scenario: Parâmetro ligado a variável

- **WHEN** o parâmetro `dimensoes` do widget vale `{{dimensoes}}`
- **THEN** a aba de dados mostra a referência à variável e não a substitui por uma escolha
