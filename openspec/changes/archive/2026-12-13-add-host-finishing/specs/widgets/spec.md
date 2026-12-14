## ADDED Requirements

### Requirement: Datas nas tabelas

O `data-table` SHALL mostrar a célula de um campo de tipo `date` como data, e a de um campo `datetime` como data e hora com minutos, no idioma do provider e no fuso de quem vê. A data sem hora MUST ser a mesma em qualquer fuso. Valor que não é uma data válida MUST aparecer como veio, e o evento `select` MUST levar o valor original.

#### Scenario: Data e hora em português

- **WHEN** o campo `saidaEm`, de tipo `datetime`, vale `2026-12-13T19:17:47Z`, com o provider em pt-BR e o fuso de São Paulo
- **THEN** a célula mostra 13/12/2026 e 16:17, sem os segundos

#### Scenario: Data sem hora

- **WHEN** o campo `dia`, de tipo `date`, vale `2026-12-13` e o navegador está no fuso de São Paulo
- **THEN** a célula mostra 13/12/2026, e não o dia anterior
