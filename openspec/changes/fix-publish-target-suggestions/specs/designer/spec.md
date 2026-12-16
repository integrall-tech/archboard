## MODIFIED Requirements

### Requirement: Destinos da publicação

O diálogo de publicação SHALL oferecer papéis, usuários e slots fornecidos pelo `TargetDirectory` do hospedeiro, somando aos slots os de `publish.slots`, e aceitar valores digitados. A lista de sugestões de um campo MUST NOT mostrar a opção idêntica ao texto já presente no campo.

#### Scenario: Sem diretório

- **WHEN** o hospedeiro não implementa o `TargetDirectory`
- **THEN** o diálogo aceita o papel e o slot digitados e publica com esse destino

#### Scenario: Slots do tenant

- **WHEN** `publish.slots` traz `cargo.cd` e o hospedeiro não implementa o `TargetDirectory`
- **THEN** o campo de slot sugere `cargo.cd`

#### Scenario: Valor já completo

- **WHEN** `publish.slots` traz `cargo.cd` e o autor digita `cargo.cd` no campo de slot
- **THEN** a lista de sugestões não abre, e o botão de publicar fica livre para o clique
