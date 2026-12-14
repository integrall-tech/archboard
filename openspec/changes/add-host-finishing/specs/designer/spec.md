## ADDED Requirements

### Requirement: Variáveis do hospedeiro no editor

O `DashboardEditor` SHALL aceitar em `variables` os valores que o hospedeiro passa ao visualizador e usá-los nas chamadas de dados da área de edição e da pré-visualização, acima do padrão do painel. Esses valores MUST NOT ser gravados no rascunho nem na publicação.

#### Scenario: CD escolhido fora do painel

- **WHEN** o painel tem a variável `cd` sem padrão e o hospedeiro abre o editor com `variables` `{ "cd": "CONTAGEM" }`
- **THEN** os widgets mostram os dados de CONTAGEM, e o rascunho salvo continua com a variável sem padrão

## MODIFIED Requirements

### Requirement: Destinos da publicação

O diálogo de publicação SHALL oferecer papéis, usuários e slots fornecidos pelo `TargetDirectory` do hospedeiro, somando aos slots os de `publish.slots`, e aceitar valores digitados.

#### Scenario: Sem diretório

- **WHEN** o hospedeiro não implementa o `TargetDirectory`
- **THEN** o diálogo aceita o papel e o slot digitados e publica com esse destino

#### Scenario: Slots do tenant

- **WHEN** `publish.slots` traz `cargo.cd` e o hospedeiro não implementa o `TargetDirectory`
- **THEN** o campo de slot sugere `cargo.cd`
