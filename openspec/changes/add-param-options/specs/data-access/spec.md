## ADDED Requirements

### Requirement: Opções de parâmetro

O núcleo SHALL aceitar, num parâmetro de dataset do tipo `string` ou `stringList`, a lista `options` de valores aceitos, cada um com `value` e `label` opcional, declarada na definição do dataset ou no `DatasetContract` de um dataset em processo, e SHALL devolvê-la no catálogo `/datasets`. A chamada de dados MUST recusar, com `dataset.param.invalid-option`, valor que não esteja nas opções, sem executar o dataset. A definição MUST ser recusada quando a lista tiver valor vazio ou repetido, ou quando o tipo do parâmetro não aceitar opções.

#### Scenario: Dimensão fora da lista

- **WHEN** o parâmetro `dimensoes`, de tipo `stringList`, declara as opções `cidade` e `supervisor`, e a chamada de dados envia `["cidade", "regiao"]`
- **THEN** o núcleo responde `dataset.param.invalid-option` com `name` `dimensoes` e `value` `regiao`, e o dataset não é executado

#### Scenario: Opções no catálogo

- **WHEN** o editor lê o catálogo `/datasets`
- **THEN** o parâmetro `dimensoes` vem com as opções `cidade` e `supervisor` e os rótulos declarados

#### Scenario: Opção em parâmetro numérico

- **WHEN** um administrador grava um dataset cujo parâmetro `integer` declara `options`
- **THEN** a gravação é recusada com a violação no caminho `$.params[0].options`
