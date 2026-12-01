## ADDED Requirements

### Requirement: Barra do editor com ícones

Os botões de ação do cabeçalho do editor SHALL mostrar só o ícone, com dica e rótulo acessível com o nome da ação, e a dica MUST aparecer também no foco do teclado.

#### Scenario: Dica no botão de publicar

- **WHEN** o autor passa o ponteiro ou o foco do teclado sobre o botão de publicar
- **THEN** a dica "Publicar" aparece, e o nome acessível do botão é "Publicar"

### Requirement: Ícones substituíveis pelo hospedeiro

O `ArchBoardProvider` SHALL aceitar a propriedade `icons`, que troca cada ícone da barra por nome, com uma URL de imagem ou um elemento React, mantendo o padrão dos que não forem informados.

#### Scenario: Ícone do hospedeiro

- **WHEN** o hospedeiro informa `icons={{ publish: <MeuIcone /> }}`
- **THEN** o botão de publicar mostra o elemento do hospedeiro, mantém a dica e o nome "Publicar", e os demais botões ficam com os ícones padrão
