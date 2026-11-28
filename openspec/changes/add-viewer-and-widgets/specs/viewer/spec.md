## ADDED Requirements

### Requirement: Visualizador como componente React isolado

O pacote SHALL exportar `DashboardViewer`, que exibe uma publicação a partir do identificador, sem depender de estado global.

#### Scenario: Duas instâncias na mesma página

- **WHEN** a página monta dois `DashboardViewer` com publicações diferentes
- **THEN** cada um exibe o próprio painel e alterar uma variável em um não afeta o outro

### Requirement: Contrato único de widget

O visualizador SHALL renderizar qualquer widget registrado pelo contrato `WidgetDefinition`, entregando dados já resolvidos, tamanho e tema.

#### Scenario: Widget de terceiro

- **WHEN** o hospedeiro registra um widget próprio no provider
- **THEN** um painel que usa esse tipo é exibido como os widgets do catálogo

#### Scenario: Tipo não registrado

- **WHEN** um painel usa um tipo de widget que não está registrado
- **THEN** o visualizador mostra um aviso no lugar do widget e exibe os demais

### Requirement: Estados de dados visíveis

Cada widget SHALL apresentar estados distintos de carregamento, vazio, erro e pronto.

#### Scenario: Falha em um dataset

- **WHEN** a chamada de dados de um widget falha
- **THEN** só esse widget mostra o erro com opção de tentar de novo

### Requirement: Layout em grade responsivo

O visualizador SHALL posicionar os widgets conforme o `placement` do breakpoint ativo e, na ausência dele, derivar a posição do breakpoint maior mais próximo.

#### Scenario: Tela de celular

- **WHEN** a largura do contêiner é menor que o breakpoint `xs`
- **THEN** os widgets aparecem empilhados em uma coluna, na ordem de leitura do layout maior

### Requirement: Chamadas de dados compartilhadas

O visualizador SHALL fazer uma única chamada para widgets que usam o mesmo dataset com os mesmos parâmetros.

#### Scenario: Dois widgets, um dataset

- **WHEN** dois widgets usam `vendas.total` com o mesmo período
- **THEN** o visualizador faz uma chamada `/data` e entrega o resultado aos dois

### Requirement: Atualização automática

O visualizador SHALL recarregar os dados no intervalo definido pelo painel e MUST pausar enquanto a aba estiver oculta.

#### Scenario: Aba em segundo plano

- **WHEN** o usuário troca de aba por mais tempo que o intervalo
- **THEN** nenhuma chamada é feita até a aba voltar, e ao voltar os dados são recarregados uma vez

### Requirement: Tema claro e escuro

O visualizador SHALL aplicar o esquema do painel a todos os widgets, incluindo gráficos e tabelas, e seguir o hospedeiro quando o esquema for `inherit`.

#### Scenario: Hospedeiro muda o tema

- **WHEN** o painel usa `inherit` e o hospedeiro troca para escuro
- **THEN** todos os widgets passam ao esquema escuro sem recarregar dados
