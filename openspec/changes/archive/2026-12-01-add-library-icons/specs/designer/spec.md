## ADDED Requirements

### Requirement: Biblioteca com ícones

A biblioteca do editor SHALL mostrar cada tipo de widget em ladrilho, com o ícone em cima e o nome embaixo, e o ícone de cada tipo MUST ser trocável pelo hospedeiro (`widget:<tipo>` na propriedade `icons`) ou pela definição do widget (campo `icon` com uma imagem).

#### Scenario: Ladrilho da biblioteca

- **WHEN** o autor abre a aba Componentes
- **THEN** cada tipo aparece com o ícone do pacote e o nome embaixo, e um widget do hospedeiro com `icon` em URL aparece com essa imagem
