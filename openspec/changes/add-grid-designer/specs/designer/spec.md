## ADDED Requirements

### Requirement: Editor como componente React isolado

O pacote SHALL exportar `DashboardEditor`, que edita um painel a partir do identificador e mantém todo o estado por instância.

#### Scenario: Sair do editor

- **WHEN** o hospedeiro desmonta o `DashboardEditor`
- **THEN** nenhum estado do editor permanece em memória global

### Requirement: Montagem por arrastar e soltar

O editor SHALL permitir adicionar um widget arrastando-o da biblioteca para a grade e ajustá-lo por arrasto e redimensionamento.

#### Scenario: Novo widget

- **WHEN** o autor solta um `kpi-card` sobre a grade
- **THEN** o widget é criado com o tamanho padrão da definição, fica selecionado e o painel direito mostra a configuração dele

#### Scenario: Tamanho mínimo

- **WHEN** o autor tenta reduzir um widget abaixo do tamanho mínimo da definição
- **THEN** o widget para no tamanho mínimo

### Requirement: Toda alteração é desfazível

O editor SHALL registrar cada alteração como comando reversível e manter no mínimo 100 passos de desfazer.

#### Scenario: Desfazer exclusão

- **WHEN** o autor exclui três widgets selecionados e aciona desfazer
- **THEN** os três widgets voltam com posição, dados e estilo originais

### Requirement: Datasets compatíveis com o widget

A aba de dados SHALL listar apenas datasets cujo contrato de saída atende aos papéis obrigatórios do widget selecionado.

#### Scenario: Gráfico de linha

- **WHEN** o autor abre a aba de dados de um `line`
- **THEN** só aparecem datasets com ao menos um campo de tempo ou dimensão e um campo de medida

#### Scenario: Prévia

- **WHEN** o autor escolhe um dataset e informa os parâmetros
- **THEN** a aba mostra as primeiras linhas e o widget passa a exibir os dados

### Requirement: Filtros globais sem blueprint

O editor SHALL permitir ligar um controle a uma variável global e escolher os widgets afetados, sem abrir o blueprint.

#### Scenario: Filtro de período

- **WHEN** o autor liga um `date-range` à variável `periodo` e marca dois widgets
- **THEN** mudar o período no painel recarrega só esses dois widgets

### Requirement: Edição por breakpoint

O editor SHALL permitir ajustar o layout de cada breakpoint de forma independente e redefinir um breakpoint a partir de outro.

#### Scenario: Ajuste só no celular

- **WHEN** o autor move um widget com o breakpoint `xs` ativo
- **THEN** a posição nos demais breakpoints não muda

### Requirement: Publicação validada e com destino

O editor SHALL validar o painel antes de publicar e exigir ao menos um destino.

#### Scenario: Painel com problema

- **WHEN** o autor tenta publicar um painel com um widget sem dataset obrigatório
- **THEN** a publicação não acontece e a lista de problemas leva ao widget ao clicar

#### Scenario: Publicação com destino

- **WHEN** um publicador escolhe o papel `supervisor` e o slot `home.supervisor` e confirma
- **THEN** usuários com esse papel passam a ver a publicação nesse slot

### Requirement: Salvamento automático

O editor SHALL salvar o rascunho automaticamente após alterações e mostrar o estado de salvamento.

#### Scenario: Falha de rede

- **WHEN** o salvamento falha
- **THEN** o editor mostra o estado de erro, mantém as alterações em memória e tenta de novo

### Requirement: Fidelidade ao contrato de tela

As telas do editor SHALL usar os identificadores `data-screen` e `data-testid` definidos em `docs/prototipo/contrato-de-telas.md`.

#### Scenario: Teste E2E

- **WHEN** a suíte E2E abre a tela `designer-grid` com os dados falsos do protótipo
- **THEN** todas as regiões listadas no contrato existem e mostram os mesmos valores
