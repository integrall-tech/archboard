## ADDED Requirements

### Requirement: Parâmetros efetivos para o editor

`GET /settings/effective` SHALL devolver a quem pode editar painéis os valores efetivos das chaves do grupo "Editor e layout" e de `data.min-refresh`, `export.image.enabled`, `publish.self-publish`, `blueprint.enabled` e `assistant.enabled`, sem faixa, origem ou chave secreta (ADR-023).

#### Scenario: Autor sem administração

- **WHEN** um usuário só com `DASH_AUTHOR` pede os parâmetros efetivos
- **THEN** recebe os valores dessas chaves, e `GET /settings` continua respondendo 403
