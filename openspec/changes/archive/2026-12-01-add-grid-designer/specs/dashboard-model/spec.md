## ADDED Requirements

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

O item da lista de painéis SHALL trazer o modo de layout e os destinos da publicação ativa.

#### Scenario: Lista de painéis

- **WHEN** um autor lista os painéis
- **THEN** cada item traz `layoutMode` e, se houver publicação ativa, os destinos dela

### Requirement: Diretório de destinos

O núcleo SHALL expor `GET /release-targets` a quem pode publicar, com as opções do `TargetDirectory` do hospedeiro, e responder lista vazia quando não houver diretório.

#### Scenario: Busca de papel

- **WHEN** um publicador pede `kind=role` com `q=super`
- **THEN** a resposta traz os papéis do diretório que casam com a busca
