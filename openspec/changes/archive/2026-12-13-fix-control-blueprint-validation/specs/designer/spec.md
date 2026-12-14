## ADDED Requirements

### Requirement: Controle que aciona o blueprint

A validação antes de publicar SHALL aceitar um controle sem variável quando um evento dele é a origem de uma ligação do blueprint, como o botão que emite `click` para um nó `navigate`. O controle sem variável e sem ligação MUST continuar acusado como controle sem variável.

#### Scenario: Botão que navega

- **WHEN** o painel tem um botão sem variável e o blueprint liga o `click` dele a um nó `navigate`
- **THEN** a publicação não acusa controle sem variável nesse botão

#### Scenario: Botão solto

- **WHEN** o painel tem um botão sem variável e sem ligação no blueprint
- **THEN** a publicação acusa o controle sem variável, e o problema leva ao widget
