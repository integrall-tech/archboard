## MODIFIED Requirements

### Requirement: Resumo com modo e destino

O item da lista de painéis SHALL trazer o modo de layout e, da publicação ativa, o número e os destinos.

#### Scenario: Lista de painéis

- **WHEN** um autor lista os painéis
- **THEN** cada item traz `layoutMode` e, se houver publicação ativa, `activeReleaseNumber` e os destinos dela
