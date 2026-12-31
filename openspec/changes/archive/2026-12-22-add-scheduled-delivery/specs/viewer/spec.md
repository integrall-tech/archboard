## ADDED Requirements

### Requirement: Página de desenho

O pacote SHALL exportar `DashboardSnapshot`, que lê o tíquete de desenho do fragmento da URL, abre a publicação pelas rotas `/display/*` com `Authorization: Render`, sem animações, e marca o documento como pronto quando todos os widgets terminam de carregar, informando se algum terminou com erro.

#### Scenario: Pronto depois dos dados

- **WHEN** o Chromium abre a página de desenho de um painel com três widgets
- **THEN** a marca de pronto só aparece depois que os três mostram os dados

#### Scenario: Widget com erro

- **WHEN** um dos widgets recebe erro na chamada de dados
- **THEN** a página fica pronta e informa o erro, e o desenho falha com o código do erro em vez de enviar um painel incompleto
