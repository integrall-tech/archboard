# dashboard-model Specification

## Purpose
Modelo do painel no núcleo: documento JSON versionado por `schemaVersion`, migração na leitura, rascunho, versão e publicação separados e isolamento por tenant no armazenamento (ADR-012, ADR-016, RFC-003 seção 2). Criada pelo pacote `add-core-foundation`.

## Requirements

### Requirement: Painel como documento versionado

O núcleo SHALL representar cada painel como um documento JSON com `schemaVersion`, validado contra o JSON Schema canônico antes de qualquer gravação.

#### Scenario: Painel válido é gravado

- **WHEN** um autor salva um painel que respeita o esquema da versão atual
- **THEN** o núcleo grava o rascunho e devolve o identificador e a data de alteração

#### Scenario: Painel inválido é recusado

- **WHEN** um painel tem um widget sem `type`
- **THEN** o núcleo recusa a gravação com erro 422
- **AND** a resposta indica o caminho JSON do campo com problema

### Requirement: Migração de formato na leitura

O núcleo SHALL migrar para a versão atual todo painel gravado em versão anterior e MUST preservar campos que não conhece.

#### Scenario: Painel antigo é lido

- **WHEN** um painel com `schemaVersion` menor que a atual é lido
- **THEN** o núcleo aplica as migrações em sequência e devolve o painel na versão atual

#### Scenario: Campo desconhecido sobrevive

- **WHEN** um painel contém um campo que o esquema atual não define
- **THEN** o campo permanece no documento após ler e gravar

### Requirement: Rascunho, versão e publicação separados

O núcleo SHALL manter rascunho, histórico de versões e publicações como registros distintos, e uma publicação MUST ser imutável.

#### Scenario: Edição não altera o que está publicado

- **WHEN** um painel publicado tem o rascunho alterado
- **THEN** a publicação ativa continua devolvendo o conteúdo do momento da publicação

### Requirement: Isolamento por tenant no armazenamento

O núcleo SHALL filtrar toda leitura e gravação de painel pelo tenant do escopo da requisição.

#### Scenario: Painel de outro tenant não é encontrado

- **WHEN** um usuário do tenant A pede um painel do tenant B pelo identificador
- **THEN** o núcleo responde 404

### Requirement: Widget pai validado

O núcleo SHALL aceitar o campo `parent` do widget só quando o pai existir no painel, for de tipo de estrutura, não houver ciclo, a profundidade for de no máximo 3 níveis e, em `tabs` e `carousel`, o `slot` for uma chave declarada no pai (ADR-022).

#### Scenario: Ciclo

- **WHEN** o rascunho tem `w1` com pai `w2` e `w2` com pai `w1`
- **THEN** a gravação é recusada com a violação no caminho do `parent`

### Requirement: Gravação otimista do rascunho

`GET /dashboards/{id}` SHALL devolver a revisão do rascunho em `ETag`, e `PUT /dashboards/{id}` com `If-Match` MUST gravar só se a revisão for a atual, respondendo 409 com `code` `dashboard.conflict` nos demais casos (ADR-023).

#### Scenario: Revisão antiga

- **WHEN** um `PUT` chega com `If-Match` de uma revisão já substituída
- **THEN** a resposta é 409 com `dashboard.conflict` e o rascunho não muda

### Requirement: Resumo com modo e destino

O item da lista de painéis SHALL trazer o modo de layout e, da publicação ativa, o número e os destinos.

#### Scenario: Lista de painéis

- **WHEN** um autor lista os painéis
- **THEN** cada item traz `layoutMode` e, se houver publicação ativa, `activeReleaseNumber` e os destinos dela

### Requirement: Diretório de destinos

O núcleo SHALL expor `GET /release-targets` a quem pode publicar, com as opções do `TargetDirectory` do hospedeiro, e responder lista vazia quando não houver diretório.

#### Scenario: Busca de papel

- **WHEN** um publicador pede `kind=role` com `q=super`
- **THEN** a resposta traz os papéis do diretório que casam com a busca

### Requirement: Filho de estrutura no canvas

Num painel com `layout.mode = canvas`, o núcleo SHALL aceitar no filho de uma estrutura o `placement` de canvas, em pixels relativos ao canto do pai, com as mesmas regras de pai, ciclo e profundidade do ADR-022.

#### Scenario: Grupo no canvas

- **WHEN** um painel em canvas tem um `group` e dois filhos com `placement` `{ "x": 10, "y": 20, "w": 200, "h": 100, "rotation": 0, "z": 1 }`
- **THEN** o painel é válido, e o mesmo filho com `placement` de grade é recusado
