# configuration Specification

## Purpose
Catálogo de parâmetros do núcleo: chaves com tipo, padrão e faixa, resolução em instalação, tenant e painel, leitura por interface, alteração auditada sem reinício, mensagens no idioma da requisição e invariantes de segurança sem chave (ADR-015, RFC-005). Criada pelo pacote `add-core-foundation`.

## Requirements

### Requirement: Catálogo único de parâmetros

O núcleo SHALL manter um catálogo de parâmetros com chave, tipo, valor padrão, faixa válida e nível (instalação, tenant ou painel), e MUST recusar leitura ou gravação de chave que não esteja no catálogo.

#### Scenario: Chave desconhecida

- **WHEN** um administrador tenta gravar o parâmetro `dados.maximo`
- **THEN** o núcleo recusa com erro 400 e informa que a chave não existe

### Requirement: Resolução em três níveis

O núcleo SHALL resolver cada parâmetro na ordem painel, tenant, instalação, aplicando o padrão do catálogo quando nenhum nível define valor, e MUST limitar o valor do tenant ao teto da instalação.

#### Scenario: Tenant sem valor definido

- **WHEN** um tenant nunca alterou `data.max-rows`
- **THEN** as consultas desse tenant usam o padrão do catálogo

#### Scenario: Padrão trocado pela instalação

- **WHEN** a instalação define `archboard.tenant-defaults.data.max-rows` como 2000 e o tenant não alterou a chave
- **THEN** as consultas desse tenant usam 2000

#### Scenario: Valor acima do teto

- **WHEN** um administrador de tenant grava `data.max-rows` acima de `archboard.data.max-rows-ceiling`
- **THEN** o núcleo recusa a gravação e a mensagem cita o teto

### Requirement: Parâmetros de tenant por interface

O núcleo SHALL ler e gravar parâmetros de tenant pela interface `SettingsProvider`, com implementação padrão em tabela, substituível pelo hospedeiro.

#### Scenario: Provider do hospedeiro

- **WHEN** o hospedeiro registra um bean `SettingsProvider`
- **THEN** o núcleo passa a obter os parâmetros de tenant desse bean

### Requirement: Alteração sem reinício e auditada

O sistema SHALL aplicar alterações de parâmetros de tenant sem reiniciar a aplicação e SHALL registrar cada alteração em auditoria, com valor anterior, valor novo e autor.

#### Scenario: Limite alterado

- **WHEN** um administrador reduz `data.timeout` de 15 para 10 segundos
- **THEN** a próxima consulta do tenant usa 10 segundos e a auditoria registra a mudança

### Requirement: Quem cria datasets é configurável

O sistema SHALL permitir ou negar a criação e alteração de datasets por administradores do tenant conforme o parâmetro `datasets.authoring`.

#### Scenario: Padrão da plataforma

- **WHEN** `datasets.authoring` vale `platform` e um administrador do tenant tenta criar um dataset
- **THEN** a API recusa com erro 403

#### Scenario: Plataforma cria no tenant

- **WHEN** `datasets.authoring` vale `platform` e um usuário com o papel `PLATFORM_ADMIN` cria um dataset no tenant
- **THEN** a API aceita a criação

#### Scenario: Liberado ao tenant

- **WHEN** `datasets.authoring` vale `tenant-admin`
- **THEN** um usuário com o papel `DATASET_ADMIN` no tenant cria datasets dos tipos listados em `datasets.allowed-types`

### Requirement: Mensagens no idioma da requisição

O sistema SHALL devolver erros em `application/problem+json` com `code` estável, os valores citados como extensões e o `detail` no idioma de `Accept-Language`, usando `archboard.default-locale` quando o cabeçalho falta.

#### Scenario: Requisição sem idioma

- **WHEN** uma chamada recusada não traz `Accept-Language`
- **THEN** o `detail` vem no idioma de `archboard.default-locale`

### Requirement: Invariantes de segurança sem chave de configuração

O catálogo SHALL NOT conter parâmetro que desligue isolamento por tenant, injeção de escopo pelo servidor, proteção de segredos ou a proibição de script de autor.

#### Scenario: Transação somente leitura sem chave

- **WHEN** o teste de arquitetura procura no catálogo uma chave que desligue a transação somente leitura
- **THEN** nenhuma chave é encontrada, e `data.require-readonly-user` controla só a inspeção de privilégios

#### Scenario: Revisão do catálogo

- **WHEN** o teste de arquitetura percorre o catálogo de parâmetros
- **THEN** nenhuma chave pertence à lista de invariantes da constituição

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
