## ADDED Requirements

### Requirement: Ranking na ordem recebida

O `ranking` com `asReceived` SHALL mostrar uma linha por linha recebida, na ordem recebida, sem somar nem ordenar, até `limit`. Com o papel `position` ligado, a posição exibida MUST ser a do campo, e vazia quando ele for nulo; sem ele, a posição é a ordem da linha. Sem `asReceived`, o widget continua somando por categoria e ordenando do maior para o menor.

#### Scenario: Empate e linha da média

- **WHEN** chegam as linhas (1, "Ana", 104), (2, "Beto", 98), (2, "Caio", 98) e (nulo, "Média da equipe", 95), com `asReceived` e `position` ligado
- **THEN** o widget mostra as quatro linhas nessa ordem, com as posições 1, 2, 2 e vazia

#### Scenario: Nomes iguais

- **WHEN** chegam duas linhas "Ana", com 104 e 91, com `asReceived`
- **THEN** o widget mostra duas linhas, com 104 e 91, e não uma com 195

#### Scenario: Linha sem valor

- **WHEN** uma linha chega com o valor nulo, com `asReceived`
- **THEN** ela aparece no lugar dela, com "—" no valor

### Requirement: Barra de meta

O `goal-bar` SHALL desenhar uma barra de zero até `target`, preenchida até `value`, e, com o papel opcional `expected`, uma marca no valor esperado, na mesma escala. O nome acessível MUST dizer o percentual da meta e, quando houver, o esperado.

#### Scenario: Atrás do esperado

- **WHEN** `target` é 100, `value` é 58 e `expected` é 62
- **THEN** a barra fica preenchida em 58%, a marca fica em 62% e o texto mostra os dois percentuais

#### Scenario: Sem esperado

- **WHEN** `expected` não está ligado ou é nulo
- **THEN** a barra aparece sem marca e o texto não fala do esperado

#### Scenario: Acima da meta

- **WHEN** `target` é 100 e `value` é 120
- **THEN** a barra fica cheia e o texto mostra "120%"

#### Scenario: Sem leitura

- **WHEN** `value` é nulo
- **THEN** a barra fica vazia e o texto é "—", e não "0%"
