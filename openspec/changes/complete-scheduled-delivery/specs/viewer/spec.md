## MODIFIED Requirements

### Requirement: Página de desenho

O pacote SHALL exportar `DashboardSnapshot`. O componente:
- lê do fragmento da URL o tíquete de desenho e o idioma;
- abre a publicação pelas rotas `/display/*` com `Authorization: Render`, sem animações, inclusive as imagens dos widgets `image`;
- marca o documento como pronto quando todos os widgets terminam de carregar, informando se algum terminou com erro e com qual código.

O idioma do fragmento SHALL ser usado no lugar do idioma do `ArchBoardProvider` quando estiver entre os idiomas do pacote.

#### Scenario: Pronto depois dos dados

- **WHEN** o Chromium abre a página de desenho de um painel com três widgets
- **THEN** a marca de pronto só aparece depois que os três mostram os dados

#### Scenario: Widget com erro

- **WHEN** um dos widgets recebe erro na chamada de dados
- **THEN** a página fica pronta e informa o erro com o código, e o desenho falha em vez de enviar um painel incompleto

#### Scenario: Idioma do fragmento

- **WHEN** o fragmento traz `locale=es`
- **THEN** os textos, os números e as datas do painel saem em espanhol

#### Scenario: Imagem no desenho

- **WHEN** o painel tem um widget `image` com um arquivo do repositório
- **THEN** a imagem aparece no desenho, buscada com o tíquete
