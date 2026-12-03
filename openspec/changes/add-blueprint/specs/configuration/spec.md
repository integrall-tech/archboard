## MODIFIED Requirements

### Requirement: Parâmetros efetivos para o editor

`GET /settings/effective` SHALL devolver a quem pode editar painéis os valores efetivos das chaves do grupo "Editor e layout" e de `data.min-refresh`, `export.image.enabled`, `publish.self-publish`, `publish.slots`, `blueprint.enabled`, `blueprint.navigate-routes`, `blueprint.max-expression-depth`, `blueprint.max-expression-ops`, `blueprint.max-list-size` e `assistant.enabled`, sem faixa, origem ou chave secreta (ADR-023 e adendo de 03/12/2026).

#### Scenario: Autor sem administração

- **WHEN** um usuário só com `DASH_AUTHOR` pede os parâmetros efetivos
- **THEN** recebe os valores dessas chaves, e `GET /settings` continua respondendo 403

#### Scenario: Destinos do blueprint no editor

- **WHEN** o tenant declara `blueprint.navigate-routes` e `publish.slots`
- **THEN** o editor do blueprint oferece só essas rotas e esses slots como destino de `navigate` e `popup`

### Requirement: Parâmetros efetivos para o visualizador

`GET /settings/viewer` SHALL devolver a quem pode ver painéis os valores efetivos de `export.image.enabled`, `mobile.offline-cache`, `blueprint.enabled`, `blueprint.max-steps`, `blueprint.max-expression-depth`, `blueprint.max-expression-ops` e `blueprint.max-list-size`, sem faixa, origem ou chave secreta (ADR-023, adendos de 01/12/2026 e 03/12/2026).

#### Scenario: Usuário só com visualização

- **WHEN** um usuário só com permissão de ver painéis pede os parâmetros do visualizador
- **THEN** recebe o valor efetivo de `export.image.enabled`, e `GET /settings/effective` continua respondendo 403

#### Scenario: Limite de passos do tenant

- **WHEN** o tenant define `blueprint.max-steps` como 50
- **THEN** o visualizador interrompe no passo 50 um disparo do blueprint
