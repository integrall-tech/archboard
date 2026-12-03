# blueprint Specification

## Purpose
Interações do painel como grafo de nós e ligações (eventos de widget, condição, transformação, variável, temporizador, visibilidade, popup, navegação e tempo real), com uma linguagem de expressões restrita, sem JavaScript de autor, interpretada em TypeScript e em Java com uma suíte de conformidade comum. Validação do grafo no editor e no núcleo, execução limitada por passos no visualizador, navegação entregue ao hospedeiro e console de depuração na pré-visualização (ADR-008 e adendo, RFC-004, seção 1.3). Criada pelo pacote `add-blueprint`.

## Requirements

### Requirement: Interações como grafo de nós

O sistema SHALL permitir definir interações como um grafo de nós e ligações salvo no painel, em que os nós de widget expõem os eventos e as ações declarados na definição do widget.

#### Scenario: Clique abre detalhamento

- **WHEN** o autor liga o evento `click` de um ranking à entrada `open` de um nó `popup`
- **THEN** no visualizador, clicar numa linha do ranking abre o popup configurado

### Requirement: Expressões restritas

Os nós de condição e transformação SHALL usar a linguagem de expressões restrita, e o sistema MUST NOT executar JavaScript fornecido pelo autor.

#### Scenario: Condição simples

- **WHEN** um nó `condition` tem a expressão `valor.total > 100000` e recebe um valor com `total` igual a 120000
- **THEN** o fluxo segue pela porta `true`

#### Scenario: Tentativa de acesso ao navegador

- **WHEN** o autor escreve uma expressão que referencia `window` ou `document`
- **THEN** o editor marca a expressão como inválida e o núcleo recusa salvar o painel

#### Scenario: Propriedade interna do JavaScript

- **WHEN** uma expressão tenta ler `valor.constructor` ou `valor["__proto__"]`
- **THEN** a validação recusa a expressão

#### Scenario: Predicado de lista

- **WHEN** um nó `transform` tem a expressão `contar(filtrar(valor.itens, x => x.total > 100))` e recebe três itens, dois acima de 100
- **THEN** o resultado é 2

#### Scenario: Limite de operações

- **WHEN** uma expressão percorre uma lista maior que `blueprint.max-list-size`
- **THEN** a avaliação para com erro registrado no console, e o painel continua utilizável

### Requirement: Mesma semântica no navegador e no servidor

Os interpretadores TypeScript e Java SHALL produzir o mesmo resultado para todos os casos da suíte de conformidade.

#### Scenario: Suíte no CI

- **WHEN** a suíte de conformidade roda nos dois interpretadores
- **THEN** todos os casos têm o mesmo resultado, e uma divergência falha o build

### Requirement: Validação do grafo

O sistema SHALL recusar grafos com portas inexistentes, referência a widget removido ou ciclo que não passe por um nó `timer`.

#### Scenario: Widget removido

- **WHEN** o autor exclui um widget usado por um nó do blueprint
- **THEN** o editor avisa quais nós ficam órfãos e a publicação fica bloqueada até a correção

#### Scenario: Ciclo direto

- **WHEN** o autor liga a saída de um nó `variable` de volta à sua própria entrada sem `timer`
- **THEN** o editor recusa a ligação

### Requirement: Execução limitada

O motor SHALL interromper um disparo que ultrapasse 200 passos e registrar o erro no console do painel.

#### Scenario: Limite atingido

- **WHEN** um disparo encadeia mais de 200 passos
- **THEN** a execução para, o painel continua utilizável e o console mostra o nó em que parou

### Requirement: Navegação restrita

O nó `navigate` SHALL aceitar como destino apenas painéis publicados e rotas declaradas pelo hospedeiro.

#### Scenario: Endereço externo

- **WHEN** o autor informa um endereço externo como destino
- **THEN** o editor recusa o valor

### Requirement: Nós de efeito no visualizador

O visualizador SHALL aplicar os nós `visibility`, `popup`, `navigate` e `stream` sem reorganizar a grade, sem navegar por conta própria e sem abrir canal de tempo real fora de um widget do painel.

#### Scenario: Ocultar sem reorganizar

- **WHEN** um nó `visibility` oculta um widget no meio da grade
- **THEN** o widget some e os outros continuam no mesmo lugar

#### Scenario: Popup de grupo

- **WHEN** o evento de um widget chega à entrada `open` de um `popup` que aponta para um grupo marcado com `popupOnly`
- **THEN** o grupo, que não aparece no layout, abre por cima do painel e emite `closed` ao fechar

#### Scenario: Navegação pelo hospedeiro

- **WHEN** um nó `navigate` dispara para uma rota de `blueprint.navigate-routes`
- **THEN** o visualizador emite `onNavigate` com a rota e os parâmetros calculados, e quem navega é o hospedeiro

#### Scenario: Mensagem de tempo real

- **WHEN** um nó `stream` aponta para um widget com dataset de tempo real e chega uma mensagem
- **THEN** o nó emite `message` com a linha em `valor`, pelo mesmo canal do widget

### Requirement: Ação de recarregar

Todo widget com dataset SHALL oferecer no blueprint a ação `recarregar`, sem declará-la na definição.

#### Scenario: Temporizador recarrega um cartão

- **WHEN** o `tick` de um `timer` chega à ação `recarregar` de um cartão de KPI
- **THEN** o visualizador busca de novo os dados daquele widget
