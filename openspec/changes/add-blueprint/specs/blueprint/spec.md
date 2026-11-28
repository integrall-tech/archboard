## ADDED Requirements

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
