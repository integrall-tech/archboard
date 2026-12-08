# flutter-viewer Specification

## Purpose
O visualizador nativo `archboard_flutter` (ADR-014) abre nos apps os mesmos painéis publicados no editor web: o mesmo formato, os mesmos widgets onde há versão nativa, a mesma semântica de expressões e interações, o layout adaptado ao aparelho e o uso sem conexão da última publicação, sem guardar credenciais. Pacote `add-flutter-renderer`, publicado no pub.dev como `archboard_flutter`.

## Requirements

### Requirement: Visualizador nativo com o mesmo formato

O pacote `archboard_flutter` SHALL exibir uma publicação lendo o mesmo JSON de painel e a mesma API do visualizador web, sem formato intermediário.

#### Scenario: Mesma publicação na web e no app

- **WHEN** a mesma publicação é aberta no visualizador web e no app, com os mesmos dados
- **THEN** os dois mostram os mesmos widgets, títulos e valores

#### Scenario: Versão de esquema mais nova

- **WHEN** o app recebe um painel com `schemaVersion` maior que a que conhece
- **THEN** o app mostra aviso de atualização necessária e não tenta renderizar

### Requirement: Cobertura declarada de widgets

Cada definição de widget SHALL declarar as plataformas que suporta, e o visualizador Flutter SHALL tratar um tipo sem versão nativa conforme o parâmetro `mobile.unsupported-widget`.

#### Scenario: Aviso no lugar do widget

- **WHEN** o parâmetro vale `notice` e o painel tem um `iframe`
- **THEN** o app mostra um aviso no lugar desse widget e exibe os demais

#### Scenario: Aviso ao autor

- **WHEN** um autor adiciona no editor web um widget sem versão nativa
- **THEN** o editor informa que o widget não aparece no app

### Requirement: Layout adaptado ao aparelho

O visualizador Flutter SHALL usar, no modo grade, o breakpoint correspondente à largura disponível e, no modo canvas, escalar a tela fixa preservando a proporção.

#### Scenario: Celular em retrato

- **WHEN** um painel em grade é aberto num celular em retrato
- **THEN** os widgets aparecem conforme o `placement` do breakpoint `xs`

### Requirement: Mesma semântica de expressões

O interpretador de expressões em Dart SHALL passar em todos os casos da suíte de conformidade compartilhada com TypeScript e Java.

#### Scenario: Suíte no CI

- **WHEN** a suíte de conformidade roda no interpretador Dart
- **THEN** todos os casos têm o mesmo resultado dos outros dois interpretadores, e uma divergência falha o build

### Requirement: Interações no app

O visualizador Flutter SHALL executar variáveis globais, filtros globais, filtro cruzado e blueprint com o mesmo resultado do visualizador web.

#### Scenario: Filtro de período

- **WHEN** o usuário muda o período num controle do painel no app
- **THEN** só os widgets ligados a essa variável recarregam

### Requirement: Uso offline da última publicação

O visualizador Flutter SHALL, com `mobile.offline-cache` ligado, exibir a última publicação e os últimos dados recebidos quando não houver conexão, indicando a hora da atualização.

#### Scenario: Sem conexão

- **WHEN** o app abre um painel já visto, sem conexão
- **THEN** o painel aparece com os últimos dados e a indicação de quando foram atualizados

#### Scenario: Conexão volta

- **WHEN** a conexão retorna com o painel aberto
- **THEN** o app recarrega os dados e remove a indicação de dados antigos

### Requirement: Escopo e token do app

O visualizador Flutter SHALL enviar em toda chamada o token fornecido pelo app hospedeiro e MUST NOT guardar credenciais de datasets ou de conexões.

#### Scenario: Token expirado

- **WHEN** a API responde 401 a uma chamada de dados
- **THEN** o pacote pede novo token ao app e repete a chamada uma vez
