# designer Specification

## Purpose
Editor de painéis em grade (`DashboardEditor` do `@archbase/archboard-react`): montagem por arrastar e soltar, edição por breakpoint, datasets compatíveis com o widget, filtros globais e filtro cruzado sem blueprint, comandos desfazíveis, salvamento automático sem sobrescrever outro autor, publicação validada e com destino, exportação como imagem e as telas de apoio (lista de painéis, catálogo de datasets e parâmetros do tenant), fiéis ao contrato de telas do protótipo (ADR-022, ADR-023, RFC-003, RFC-005). Criada pelo pacote `add-grid-designer`.

## Requirements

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

### Requirement: Gravação sem sobrescrever outro autor

O editor SHALL salvar o rascunho com a revisão que leu e, quando o servidor recusar por conflito, avisar o autor, manter as alterações em memória e oferecer recarregar o rascunho atual.

#### Scenario: Duas abas

- **WHEN** o mesmo painel está aberto em duas abas e a primeira salva
- **THEN** o salvamento da segunda recebe conflito, nada é sobrescrito e a segunda aba mostra o aviso com a opção de recarregar

### Requirement: Widgets de estrutura no editor

O editor SHALL permitir soltar widgets dentro de `tabs`, `container`, `group` e `carousel`, movê-los para fora e editar a grade interna, gravando o widget pai no campo `parent` (ADR-022).

#### Scenario: Widget numa aba

- **WHEN** o autor solta um `kpi-card` na aba "Vendas" de um `tabs`
- **THEN** o widget recebe `parent` com o id do `tabs` e o slot da aba, e só aparece quando essa aba está ativa

#### Scenario: Excluir a estrutura

- **WHEN** o autor exclui um `container` com dois filhos e aciona desfazer
- **THEN** a exclusão remove o container e os filhos, e desfazer devolve os três

### Requirement: Filtro cruzado sem blueprint

A aba de interação SHALL permitir ligar o evento `select` de um gráfico ou tabela a uma variável global, gravando em `interactions`.

#### Scenario: Clique filtra o painel

- **WHEN** o autor liga o `select` da rosca de famílias à variável `familia`
- **THEN** o widget passa a ter `interactions` com `select` e `familia`, e a pré-visualização filtra os widgets que usam `{{familia}}` ao clicar numa fatia

### Requirement: Destinos da publicação

O diálogo de publicação SHALL oferecer papéis, usuários e slots fornecidos pelo `TargetDirectory` do hospedeiro, somando aos slots os de `publish.slots`, e aceitar valores digitados. A lista de sugestões de um campo MUST NOT mostrar a opção idêntica ao texto já presente no campo.

#### Scenario: Sem diretório

- **WHEN** o hospedeiro não implementa o `TargetDirectory`
- **THEN** o diálogo aceita o papel e o slot digitados e publica com esse destino

#### Scenario: Slots do tenant

- **WHEN** `publish.slots` traz `cargo.cd` e o hospedeiro não implementa o `TargetDirectory`
- **THEN** o campo de slot sugere `cargo.cd`

#### Scenario: Valor já completo

- **WHEN** `publish.slots` traz `cargo.cd` e o autor digita `cargo.cd` no campo de slot
- **THEN** a lista de sugestões não abre, e o botão de publicar fica livre para o clique

### Requirement: Parâmetros do tenant no editor

O editor SHALL usar os valores efetivos dos parâmetros do tenant (passos de desfazer, intervalo do salvamento automático, grade de painéis novos, tipos de widget liberados, exportação em imagem, intervalo mínimo de atualização).

#### Scenario: Tipos liberados

- **WHEN** o tenant libera só `kpi-card` e `line` em `widgets.enabled-types`
- **THEN** a biblioteca de componentes mostra só esses dois tipos

### Requirement: Exportar como imagem

O editor e o visualizador SHALL exportar o painel como imagem PNG quando `export.image.enabled` estiver ligado, e esconder a ação quando estiver desligado.

#### Scenario: Exportação desligada

- **WHEN** o tenant desliga `export.image.enabled`
- **THEN** a ação de exportar não aparece

#### Scenario: Exportar do visualizador

- **WHEN** `export.image.enabled` está ligado e um usuário que só vê painéis exporta o painel publicado
- **THEN** recebe um arquivo PNG com o painel como está na tela, com os filtros aplicados

### Requirement: Comparação com o protótipo

A suíte E2E SHALL abrir cada tela do contrato no protótipo e na implementação e conferir as mesmas regiões `data-testid` e os mesmos valores visíveis, sem comparar cores e fontes.

#### Scenario: Tela de designer

- **WHEN** a comparação roda para `designer-grid`
- **THEN** as regiões do contrato existem nas duas telas e os valores dos widgets são os mesmos

### Requirement: Estado na lista de painéis

A lista de painéis SHALL mostrar o estado de cada painel como no protótipo: rascunho, ou publicado com o número da publicação ativa.

#### Scenario: Painel publicado

- **WHEN** a publicação ativa de um painel é a de número 3
- **THEN** a lista mostra "Publicado · v3"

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

### Requirement: Biblioteca com ícones

A biblioteca do editor SHALL mostrar cada tipo de widget em ladrilho, com o ícone em cima e o nome embaixo, e o ícone de cada tipo MUST ser trocável pelo hospedeiro (`widget:<tipo>` na propriedade `icons`) ou pela definição do widget (campo `icon` com uma imagem).

#### Scenario: Ladrilho da biblioteca

- **WHEN** o autor abre a aba Componentes
- **THEN** cada tipo aparece com o ícone do pacote e o nome embaixo, e um widget do hospedeiro com `icon` em URL aparece com essa imagem

### Requirement: Parâmetro com a parte de um período

A validação antes de publicar SHALL aceitar, num parâmetro de widget, a referência `{{<variável>.inicio}}` ou `{{<variável>.fim}}` quando `<variável>` é uma variável `dateRange` do painel, como o visualizador a resolve. Qualquer outro caminho MUST ser acusado como variável inexistente.

#### Scenario: Início e fim do período

- **WHEN** o painel tem a variável `periodo` do tipo `dateRange` e um widget passa `de: "{{periodo.inicio}}"` e `ate: "{{periodo.fim}}"`
- **THEN** a publicação não acusa variável inexistente nesse widget

#### Scenario: Caminho que não existe

- **WHEN** um widget passa `"{{periodo.meio}}"`, ou `"{{filial.codigo}}"` com `filial` do tipo `string`
- **THEN** a publicação acusa a variável inexistente com o caminho escrito, e o problema leva ao widget

### Requirement: Controle que aciona o blueprint

A validação antes de publicar SHALL aceitar um controle sem variável quando um evento dele é a origem de uma ligação do blueprint, como o botão que emite `click` para um nó `navigate`. O controle sem variável e sem ligação MUST continuar acusado como controle sem variável.

#### Scenario: Botão que navega

- **WHEN** o painel tem um botão sem variável e o blueprint liga o `click` dele a um nó `navigate`
- **THEN** a publicação não acusa controle sem variável nesse botão

#### Scenario: Botão solto

- **WHEN** o painel tem um botão sem variável e sem ligação no blueprint
- **THEN** a publicação acusa o controle sem variável, e o problema leva ao widget

### Requirement: Variáveis do hospedeiro no editor

O `DashboardEditor` SHALL aceitar em `variables` os valores que o hospedeiro passa ao visualizador e usá-los nas chamadas de dados da área de edição e da pré-visualização, acima do padrão do painel. Esses valores MUST NOT ser gravados no rascunho nem na publicação.

#### Scenario: CD escolhido fora do painel

- **WHEN** o painel tem a variável `cd` sem padrão e o hospedeiro abre o editor com `variables` `{ "cd": "CONTAGEM" }`
- **THEN** os widgets mostram os dados de CONTAGEM, e o rascunho salvo continua com a variável sem padrão

### Requirement: Fechar o editor sem perder alterações

O editor SHALL gravar a alteração pendente ao ser desmontado pelo hospedeiro, sem esperar `editor.autosave`, e MUST NOT gravar depois de um conflito de revisão. O comando "Sair" SHALL fechar o editor somente com o rascunho gravado ou com a confirmação do autor de sair sem salvar. Com alteração pendente, fechar ou recarregar a página SHALL pedir confirmação pelo navegador.

#### Scenario: Aba do hospedeiro fechada logo depois de editar

- **WHEN** o autor altera o painel e o hospedeiro desmonta o editor antes de `editor.autosave`
- **THEN** o rascunho é gravado uma vez, com a última alteração

#### Scenario: Desmontado durante uma gravação

- **WHEN** o autor altera o painel enquanto uma gravação está em andamento e o hospedeiro desmonta o editor
- **THEN** a alteração é gravada assim que a gravação em andamento termina, com a revisão que ela devolveu

#### Scenario: Desmontado depois de conflito

- **WHEN** o editor está em conflito de revisão e o hospedeiro o desmonta
- **THEN** nenhuma gravação é enviada, e o rascunho do outro autor permanece

#### Scenario: Sair com falha de rede

- **WHEN** o autor aciona "Sair" e a gravação falha
- **THEN** o editor continua aberto, com as alterações, e oferece "Continuar editando" e "Sair sem salvar"

#### Scenario: Recarregar a página

- **WHEN** há alteração pendente e o autor recarrega a página
- **THEN** o navegador pede confirmação antes de recarregar

#### Scenario: Nada a gravar

- **WHEN** o rascunho já está gravado e o autor sai, ou o hospedeiro desmonta o editor
- **THEN** o editor fecha sem gravação nova e sem pergunta

### Requirement: Parâmetro pelo tipo

A aba de dados do widget SHALL mostrar cada parâmetro do dataset pelo tipo: lista de escolha única para `string` com opções, lista de escolha múltipla para `stringList` com opções, mantendo a ordem escolhida, e interruptor de sim e não para `boolean`. Os demais parâmetros continuam como campo de texto. Valor que é referência a variável MUST continuar como referência, sem ser trocado pelo campo.

#### Scenario: Dimensões escolhidas da lista

- **WHEN** o autor abre a aba de dados de um widget cujo dataset declara `dimensoes` com as opções `cidade` e `supervisor`
- **THEN** o campo oferece as duas opções com os rótulos declarados, e escolher `supervisor` e depois `cidade` grava `["supervisor", "cidade"]` nos parâmetros do widget

#### Scenario: Sim ou não

- **WHEN** o dataset declara o parâmetro `somenteAtivos` do tipo `boolean`
- **THEN** a aba de dados mostra um interruptor, e ligá-lo grava `true`, e não o texto "true"

#### Scenario: Parâmetro ligado a variável

- **WHEN** o parâmetro `dimensoes` do widget vale `{{dimensoes}}`
- **THEN** a aba de dados mostra a referência à variável e não a substitui por uma escolha
