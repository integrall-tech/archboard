# viewer Specification

## Purpose
Exibição de painéis publicados no pacote React `archboard-react`: componente isolado por instância, contrato único de widget, estados de dados, grade responsiva, chamadas de dados compartilhadas, atualização automática, tema, paletas, variáveis e barra de filtros (RFC-003, RFC-004 seções 1.1 e 1.2, ADR-004, ADR-010, ADR-020). Criada pelo pacote `add-viewer-and-widgets`.

## Requirements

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

#### Scenario: Gráfico no tema do hospedeiro

- **WHEN** o hospedeiro define no Mantine a fonte e as cores de texto e borda
- **THEN** os gráficos e as tabelas usam essa fonte e essas cores no esquema em vigor

### Requirement: Paletas categóricas

O visualizador SHALL colorir as séries com a paleta do painel, escolhida entre as embutidas (`default`, `cool`, `warm`, `mono`) e as paletas do tenant informadas pelo hospedeiro no provider, cada uma com cores para o esquema claro e o escuro. Paleta do hospedeiro com o identificador de uma embutida MUST substituí-la. Identificador desconhecido MUST usar a `default`, sem erro. Toda cor embutida MUST ter contraste de pelo menos 3:1 com o fundo padrão do esquema.

#### Scenario: Paleta do tenant

- **WHEN** o hospedeiro informa a paleta `vendax` e o painel usa `palette: "vendax"`
- **THEN** os gráficos usam as cores dessa paleta no esquema em vigor

#### Scenario: Paleta desconhecida

- **WHEN** o painel usa uma paleta que não existe
- **THEN** os gráficos usam a paleta `default` e nenhum erro é mostrado

### Requirement: Valores de período

Uma variável `dateRange` SHALL aceitar o objeto `{ "inicio": "AAAA-MM-DD", "fim": "AAAA-MM-DD" }`, um mês `"AAAA-MM"` ou um preset (`today`, `yesterday`, `last7Days`, `last30Days`, `thisMonth`, `lastMonth`, `thisYear`). O visualizador MUST converter o valor no objeto antes da chamada de dados, calculando os presets no fuso do navegador. Mês e preset de mês ou ano cobrem o período inteiro; `last7Days` e `last30Days` terminam hoje. Valor que não se encaixa em nenhuma forma MUST ser tratado como ausente.

#### Scenario: Preset do mês

- **WHEN** a variável `periodo` vale `thisMonth` e hoje é 29/11/2026
- **THEN** a chamada de dados recebe `periodo` igual a `{ "inicio": "2026-11-01", "fim": "2026-11-30" }`

#### Scenario: Mês informado pelo hospedeiro

- **WHEN** o hospedeiro passa `variables={{ periodo: "2026-10" }}`
- **THEN** a chamada recebe `{ "inicio": "2026-10-01", "fim": "2026-10-31" }`

### Requirement: Origem e precedência das variáveis

O valor de uma variável SHALL vir, da maior para a menor precedência, da escolha do usuário num controle do painel, da propriedade `variables` do hospedeiro, da URL e do padrão do painel. A URL MUST valer só para variáveis com `source: "url"`, pelo parâmetro `v.<chave>`; lista vem do parâmetro repetido, e número e booleano são convertidos pelo tipo da variável.

#### Scenario: Link com filial

- **WHEN** a variável `filial` tem `source: "url"` e a página abre com `?v.filial=mga`
- **THEN** os widgets recebem `filial` igual a `mga`, e um parâmetro `v.filial` não altera variável sem `source: "url"`

#### Scenario: Escolha do usuário

- **WHEN** o hospedeiro passa `filial` e o usuário escolhe outra filial no controle do painel
- **THEN** vale a escolha do usuário, só naquela instância do visualizador

### Requirement: Barra de filtros

A região `viewer-filters` SHALL mostrar um controle para cada item de `filters`, conforme o tipo da variável, com o `label` dela: período com os presets e os últimos 12 meses; texto, número, data e booleano com o campo correspondente; e, quando a variável declara `options` (lista de `{ "value", "label" }`), seleção única ou, para `list`, múltipla. Mudar um controle MUST refazer só as chamadas cujos parâmetros mudaram. O campo `targets` do filtro é informativo; o que cada widget recebe vem dos parâmetros dele.

#### Scenario: Trocar a filial

- **WHEN** o usuário escolhe Maringá no filtro de filial
- **THEN** os widgets cujos parâmetros usam `{{filial}}` são recarregados com `mga`, e os demais não fazem nova chamada

### Requirement: Filtro cruzado no visualizador

O visualizador SHALL gravar na variável indicada em `interactions` o `value` de cada evento `select` do widget, como escolha do usuário, e limpar a escolha quando o mesmo valor for selecionado de novo.

#### Scenario: Clique numa fatia

- **WHEN** a rosca tem `interactions` com `select` e `familia`, e o usuário clica em "Bebidas"
- **THEN** a variável `familia` vale "Bebidas", e só as chamadas cujos parâmetros usam `{{familia}}` são refeitas

#### Scenario: Segundo clique

- **WHEN** o usuário clica de novo em "Bebidas"
- **THEN** a escolha é limpa e a variável volta ao valor de menor precedência

### Requirement: Controles gravam variáveis

O visualizador SHALL entregar a cada controle o valor atual da variável em `value` e gravar a variável quando o controle emitir `change`.

#### Scenario: Seleção de filial

- **WHEN** um `select` ligado à variável `filial` emite `change` com "mga"
- **THEN** a variável `filial` vale "mga" e a barra de filtros mostra o mesmo valor

### Requirement: Widgets de estrutura

O visualizador SHALL desenhar os filhos de cada widget de estrutura na grade interna do pai, com o breakpoint escolhido pela largura do pai (ADR-022).

#### Scenario: Abas

- **WHEN** um `tabs` tem dois filhos na aba "Vendas" e um na aba "Metas"
- **THEN** só os da aba ativa aparecem, e trocar de aba não refaz chamadas de dados já feitas

### Requirement: Estilo por widget

O visualizador SHALL aplicar as chaves de `style` do widget (`background`, `borderColor`, `borderWidth`, `radius`, `padding`, `textColor`, `showTitle`) sobre o tema do painel, mantendo o tema nas chaves ausentes.

#### Scenario: Fundo próprio

- **WHEN** um widget tem `style.background` e o painel está no tema escuro
- **THEN** o cartão usa o fundo do widget, e a borda e o texto seguem o tema

### Requirement: Página de desenho

O pacote SHALL exportar `DashboardSnapshot`, que lê o tíquete de desenho do fragmento da URL, abre a publicação pelas rotas `/display/*` com `Authorization: Render`, sem animações, e marca o documento como pronto quando todos os widgets terminam de carregar, informando se algum terminou com erro.

#### Scenario: Pronto depois dos dados

- **WHEN** o Chromium abre a página de desenho de um painel com três widgets
- **THEN** a marca de pronto só aparece depois que os três mostram os dados

#### Scenario: Widget com erro

- **WHEN** um dos widgets recebe erro na chamada de dados
- **THEN** a página fica pronta e informa o erro, e o desenho falha com o código do erro em vez de enviar um painel incompleto
