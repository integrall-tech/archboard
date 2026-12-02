## MODIFIED Requirements

### Requirement: Dados pelo link de exibição

O núcleo SHALL aceitar `GET /display/release`, `POST /display/data` e `GET /display/streams/{dataset}` só com um token de exibição válido, aplicando o escopo fixo do link e limitando o acesso à publicação dele (ADR-024 e adendo).

#### Scenario: Outra publicação pelo mesmo token

- **WHEN** um telão chama dados com um token válido informando um widget de outra publicação
- **THEN** o núcleo recusa a chamada e não executa o dataset

#### Scenario: Escopo fixo do link

- **WHEN** um link foi criado com `vendedorId = 42` e o dataset filtra por `:scope.vendedorId`
- **THEN** as linhas exibidas no telão são só as do vendedor 42, sem parâmetro de escopo vindo do navegador

#### Scenario: Tempo real no telão pelo link

- **WHEN** um telão aberto pelo link mostra um widget com dataset `stream`
- **THEN** o canal de tempo real é aberto com `Authorization: Display`, e as mensagens passam pelo escopo fixo do link
