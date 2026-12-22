# data-access Specification

## Purpose
Acesso a dados do núcleo: chamada única por chave de dataset, escopo injetado pelo servidor, dataset SQL restrito a leitura, regra de tenant obrigatória, dataset em processo e auditoria de cada execução (ADR-007, RFC-002). Criada pelo pacote `add-core-foundation`.

## Requirements

### Requirement: Chamada única de dados por chave de dataset

O sistema SHALL servir dados de widgets somente pela chamada `POST /data`, que recebe a chave do dataset e parâmetros, e MUST NOT aceitar SQL, URL ou credencial vindos do cliente.

#### Scenario: Widget pede dados

- **WHEN** o visualizador chama `/data` com um dataset referenciado por um widget do painel
- **THEN** o núcleo devolve campos, linhas e metadados de cache

#### Scenario: Dataset não referenciado pelo painel

- **WHEN** a chamada informa um dataset que nenhum widget do painel usa
- **THEN** o núcleo recusa com erro 403

### Requirement: Escopo injetado pelo servidor

O núcleo SHALL obter tenant, usuário e atributos de escopo do `ScopeResolver` e MUST recusar parâmetros reservados enviados pelo cliente.

#### Scenario: Cliente tenta informar o tenant

- **WHEN** o corpo da chamada contém o parâmetro `tenantId`
- **THEN** o núcleo recusa com erro 400

#### Scenario: Dois tenants, mesmo painel

- **WHEN** usuários de dois tenants abrem painéis iguais ligados ao mesmo dataset
- **THEN** cada um recebe apenas linhas do próprio tenant

#### Scenario: Vendedor vê só a própria carteira

- **WHEN** um dataset declara escopo por atributo `vendedorId` e um vendedor chama `/data`
- **THEN** as linhas devolvidas pertencem apenas a esse vendedor

#### Scenario: Atributo de escopo do tipo lista

- **WHEN** o atributo de escopo usado pelo dataset é uma lista
- **THEN** em PostgreSQL o núcleo liga a lista como array, e nos demais bancos a expande em `IN` até `archboard.data.max-list-size` elementos

#### Scenario: Variáveis de sessão só em PostgreSQL

- **WHEN** a conexão do dataset é PostgreSQL, conforme os metadados da conexão
- **THEN** a transação recebe `SET LOCAL app.tenant_id` e `app.user_id` antes da consulta
- **AND** em outros bancos nenhuma variável de sessão é definida

#### Scenario: Usuário sem o atributo de escopo

- **WHEN** um usuário sem o atributo `vendedorId` e sem papel de bypass chama um dataset com escopo por esse atributo
- **THEN** o núcleo recusa com erro 403 e não executa a consulta

#### Scenario: Papel de bypass

- **WHEN** um usuário com um papel listado em `scope.bypassRoles` do dataset chama `/data`
- **THEN** o núcleo liga o parâmetro de escopo como nulo e o usuário recebe as linhas de todo o tenant

#### Scenario: Atributo do tipo lista vazio

- **WHEN** o atributo de escopo é uma lista vazia
- **THEN** a resposta não tem linhas

### Requirement: Dataset SQL restrito

O núcleo SHALL aceitar em dataset `sql` uma única instrução de leitura com parâmetros por bind, executada em transação somente leitura imposta pelo núcleo, com limite de linhas e de tempo, e MUST NOT criar objetos no banco de origem.

#### Scenario: Escrita dentro do dataset

- **WHEN** a instrução de um dataset chama uma função que tenta gravar numa tabela
- **THEN** o banco recusa a operação pela transação somente leitura e o widget recebe erro

#### Scenario: Conexão com privilégio de escrita

- **WHEN** um administrador cadastra uma conexão PostgreSQL cujo usuário tem INSERT em alguma tabela e `data.require-readonly-user` está ligado
- **THEN** o núcleo recusa a conexão e informa o privilégio encontrado

#### Scenario: Limite efetivo

- **WHEN** o dataset declara 500 linhas e o tenant permite 5000
- **THEN** a consulta devolve no máximo 500 linhas

#### Scenario: Segunda instrução

- **WHEN** um administrador salva um dataset cujo texto contém duas instruções
- **THEN** o núcleo recusa a gravação

#### Scenario: Limite de linhas

- **WHEN** a consulta devolve mais linhas que `maxRows`
- **THEN** a resposta traz `maxRows` linhas e `truncated` verdadeiro

### Requirement: Regra de tenant obrigatória

O núcleo SHALL impedir a publicação de painel que use dataset de tenant sem regra de tenant declarada. Datasets da plataforma SHALL ficar em armazenamento próprio, sem tenant, gravado apenas por `PLATFORM_ADMIN`.

#### Scenario: Dataset sem regra de tenant

- **WHEN** um painel usa um dataset `sql` cuja definição não referencia `:tenantId`
- **THEN** a publicação é recusada e a mensagem nomeia o dataset

#### Scenario: Chave já usada pela plataforma

- **WHEN** um administrador de tenant cria um dataset com a chave de um dataset da plataforma
- **THEN** o núcleo recusa a criação

### Requirement: Dataset em processo

O núcleo SHALL executar datasets `provider` chamando o bean `DatasetProvider` registrado com a mesma chave, passando o escopo resolvido.

#### Scenario: Provider do hospedeiro

- **WHEN** o hospedeiro registra um `DatasetProvider` com a chave `metas.vendedor`
- **THEN** o dataset aparece no catálogo com o contrato declarado pelo bean

### Requirement: Auditoria de execução

O núcleo SHALL registrar um evento de auditoria por execução de dataset, com tenant, usuário, dataset, painel, parâmetros, duração e número de linhas.

#### Scenario: Consulta registrada

- **WHEN** uma chamada `/data` termina, com sucesso ou erro
- **THEN** existe um evento `data.query` correspondente no `AuditSink`

### Requirement: Dados pelo link de exibição

O núcleo SHALL aceitar `GET /display/release`, `GET /display/settings`, `POST /display/data` e `GET /display/streams/{dataset}` só com um token de exibição válido, aplicando o escopo fixo do link e limitando o acesso à publicação dele (ADR-024 e adendos). `GET /display/settings` devolve, para o tenant do link, os mesmos valores efetivos de `GET /settings/viewer`.

#### Scenario: Outra publicação pelo mesmo token

- **WHEN** um telão chama dados com um token válido informando um widget de outra publicação
- **THEN** o núcleo recusa a chamada e não executa o dataset

#### Scenario: Escopo fixo do link

- **WHEN** um link foi criado com `vendedorId = 42` e o dataset filtra por `:scope.vendedorId`
- **THEN** as linhas exibidas no telão são só as do vendedor 42, sem parâmetro de escopo vindo do navegador

#### Scenario: Tempo real no telão pelo link

- **WHEN** um telão aberto pelo link mostra um widget com dataset `stream`
- **THEN** o canal de tempo real é aberto com `Authorization: Display`, e as mensagens passam pelo escopo fixo do link

#### Scenario: Parâmetros do visualizador no telão

- **WHEN** um telão aberto pelo link executa o blueprint do painel
- **THEN** o limite de passos e os limites das expressões são os do tenant do link, lidos de `GET /display/settings` com `Authorization: Display`

### Requirement: Opções de parâmetro

O núcleo SHALL aceitar, num parâmetro de dataset do tipo `string` ou `stringList`, a lista `options` de valores aceitos, cada um com `value` e `label` opcional, declarada na definição do dataset ou no `DatasetContract` de um dataset em processo, e SHALL devolvê-la no catálogo `/datasets`. A chamada de dados MUST recusar, com `data.param.invalid-option`, valor que não esteja nas opções, sem executar o dataset. A definição MUST ser recusada quando a lista tiver valor vazio ou repetido, ou quando o tipo do parâmetro não aceitar opções.

#### Scenario: Dimensão fora da lista

- **WHEN** o parâmetro `dimensoes`, de tipo `stringList`, declara as opções `cidade` e `supervisor`, e a chamada de dados envia `["cidade", "regiao"]`
- **THEN** o núcleo responde `data.param.invalid-option` com `name` `dimensoes` e `value` `regiao`, e o dataset não é executado

#### Scenario: Opções no catálogo

- **WHEN** o editor lê o catálogo `/datasets`
- **THEN** o parâmetro `dimensoes` vem com as opções `cidade` e `supervisor` e os rótulos declarados

#### Scenario: Opção em parâmetro numérico

- **WHEN** um administrador grava um dataset cujo parâmetro `integer` declara `options`
- **THEN** a gravação é recusada com a violação no caminho `$.params[0].options`
