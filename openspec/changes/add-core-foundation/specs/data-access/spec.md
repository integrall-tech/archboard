## ADDED Requirements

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

### Requirement: Dataset SQL restrito

O núcleo SHALL aceitar em dataset `sql` uma única instrução de leitura com parâmetros por bind, executada em conexão somente leitura, com limite de linhas e de tempo.

#### Scenario: Segunda instrução

- **WHEN** um administrador salva um dataset cujo texto contém duas instruções
- **THEN** o núcleo recusa a gravação

#### Scenario: Limite de linhas

- **WHEN** a consulta devolve mais linhas que `maxRows`
- **THEN** a resposta traz `maxRows` linhas e `truncated` verdadeiro

### Requirement: Regra de tenant obrigatória

O núcleo SHALL impedir a publicação de painel que use dataset sem regra de tenant declarada, salvo dataset marcado como global por administrador da plataforma.

#### Scenario: Dataset sem regra de tenant

- **WHEN** um painel usa um dataset `sql` cuja definição não referencia `:tenantId`
- **THEN** a publicação é recusada e a mensagem nomeia o dataset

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
