## ADDED Requirements

### Requirement: Parâmetros efetivos para o editor

`GET /settings/effective` SHALL devolver a quem pode editar painéis os valores efetivos das chaves do grupo "Editor e layout" e de `data.min-refresh`, `export.image.enabled`, `publish.self-publish`, `blueprint.enabled` e `assistant.enabled`, sem faixa, origem ou chave secreta (ADR-023).

#### Scenario: Autor sem administração

- **WHEN** um usuário só com `DASH_AUTHOR` pede os parâmetros efetivos
- **THEN** recebe os valores dessas chaves, e `GET /settings` continua respondendo 403

### Requirement: Parâmetros efetivos para o visualizador

`GET /settings/viewer` SHALL devolver a quem pode ver painéis os valores efetivos de `export.image.enabled` e `mobile.offline-cache`, sem faixa, origem ou chave secreta (ADR-023, adendo).

#### Scenario: Usuário só com visualização

- **WHEN** um usuário só com permissão de ver painéis pede os parâmetros do visualizador
- **THEN** recebe o valor efetivo de `export.image.enabled`, e `GET /settings/effective` continua respondendo 403
