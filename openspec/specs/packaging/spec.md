# packaging Specification

## Purpose
Templates, pacotes e modo serviço. Templates são painéis sem tenant, do produto ou do tenant, aplicados com o relatório de datasets presentes e ausentes. Pacotes levam painéis, datasets do tenant sem segredo e arquivos entre ambientes: exportação, leitura segura do ZIP, análise sem gravar e importação atômica com ids preservados (ADR-012 e adendo, ADR-028). O repositório de arquivos aceita só imagens e fontes conferidas pelo conteúdo, e o widget `iframe` só abre origens permitidas, isolado. O modo serviço (`archboard-server`, ADR-027 e adendos) expõe a mesma API do modo embarcado, com identidade por JWT, aplicação web com login OIDC e PKCE, imagem Docker e incorporação por iframe com token curto (RFC-003, seção 4; RFC-004, seções 4 e 5; RFC-001, seção 7). Criada pelo pacote `add-templates-packages-server`.

## Requirements

### Requirement: Templates independentes de tenant

O sistema SHALL armazenar templates sem tenant, referenciando datasets por chave, e ao aplicar SHALL informar quais chaves existem no tenant e quais faltam.

#### Scenario: Template com dataset ausente

- **WHEN** o autor aplica um template que usa um dataset inexistente no tenant
- **THEN** o painel é criado, o widget correspondente fica em estado sem dados e o relatório nomeia o dataset que falta

### Requirement: Exportação sem segredos nem dados

O sistema SHALL exportar painéis em um ZIP com manifesto e MUST NOT incluir credenciais, conexões ou linhas de dados.

#### Scenario: Conteúdo do pacote

- **WHEN** um administrador exporta dois painéis
- **THEN** o ZIP contém `manifest.json`, os dois painéis, as definições de dataset sem segredo e os recursos usados

### Requirement: Importação com análise prévia

O sistema SHALL analisar o pacote e apresentar um relatório antes de gravar qualquer coisa, e SHALL gravar a importação em uma única transação.

#### Scenario: Conflito de painel

- **WHEN** o pacote traz um painel com identificador já existente no tenant
- **THEN** o relatório marca o conflito e o usuário escolhe entre criar cópia, substituir ou ignorar

#### Scenario: Falha no meio da importação

- **WHEN** a gravação de um dos painéis falha
- **THEN** nenhum painel do pacote é gravado

### Requirement: Leitura segura de pacotes

O sistema SHALL recusar pacotes acima do tamanho máximo, com caminhos fora da raiz, com taxa de compressão excessiva ou com tipos de arquivo não permitidos.

#### Scenario: Caminho fora da raiz

- **WHEN** o ZIP contém uma entrada com `../` no caminho
- **THEN** a análise recusa o pacote inteiro

### Requirement: Migração de pacotes antigos

O sistema SHALL importar pacotes com `formatVersion` e `schemaVersion` anteriores, aplicando as migrações, e SHALL recusar versões mais novas que a conhecida.

#### Scenario: Pacote mais novo

- **WHEN** o pacote declara `formatVersion` maior que a suportada
- **THEN** a análise recusa o pacote e informa a versão mínima do editor necessária

### Requirement: Modo serviço com identidade por token

O `archboard-server` SHALL resolver tenant, usuário, papéis e atributos de escopo a partir de um JWT de emissor configurado, e MUST NOT manter senhas de usuário.

#### Scenario: Token de emissor desconhecido

- **WHEN** uma requisição chega com token assinado por emissor não configurado
- **THEN** o servidor responde 401

### Requirement: Mesma API nos dois modos

O modo serviço SHALL expor a mesma API `/api/archboard/v1` do modo embarcado, e a aplicação web própria SHALL usar apenas o que o pacote `archboard-react` exporta.

#### Scenario: Suíte de API

- **WHEN** a suíte de testes de API roda contra a aplicação de exemplo embarcada e contra o `archboard-server`
- **THEN** os mesmos testes passam nos dois

### Requirement: Arquivos só de tipos seguros

O repositório de arquivos SHALL aceitar só imagens PNG, JPEG e WebP e fontes WOFF2, WOFF e TTF, conferidas pelo conteúdo, e MUST NOT aceitar SVG.

#### Scenario: SVG recusado

- **WHEN** alguém envia um arquivo SVG ao `/assets`, ou um pacote traz um SVG em `assets/`
- **THEN** o arquivo é recusado, e no pacote a análise recusa o pacote inteiro

### Requirement: Widget iframe isolado

O widget `iframe` SHALL abrir só origens de `widgets.iframe-allowed-origins`, conferidas ao salvar, ao publicar e no visualizador, sempre com `sandbox`, e MUST NOT combinar `allow-scripts` com `allow-same-origin`.

#### Scenario: Origem fora da lista

- **WHEN** um painel tem um `iframe` apontando para uma origem fora da lista do tenant
- **THEN** a gravação do painel é recusada, e um painel antigo com essa origem mostra o widget bloqueado no visualizador

### Requirement: Importação sem estado no servidor

O sistema SHALL analisar e importar o pacote sem guardar nada entre as duas chamadas: a importação recebe o ZIP de novo, com a escolha por painel.

#### Scenario: Pacote alterado entre análise e importação

- **WHEN** a importação recebe um ZIP diferente do analisado
- **THEN** a importação analisa de novo e decide sobre o ZIP recebido

### Requirement: Incorporação por iframe com token curto

O `archboard-server` SHALL trocar o JWT do produto chamador por um token de incorporação de curta duração, válido só para uma publicação ou slot, e SHALL servir a página de incorporação só para as origens de `embed.allowed-origins`.

#### Scenario: Token de incorporação vencido

- **WHEN** a página de incorporação abre com um token vencido
- **THEN** o servidor responde 401 e o visualizador não carrega dados

#### Scenario: Origem não cadastrada

- **WHEN** uma página de outra origem tenta incorporar o painel
- **THEN** o navegador recusa pelo `frame-ancestors`, que só lista as origens do tenant

### Requirement: Importação atômica com ids preservados

O sistema SHALL gravar a importação por uma única operação do `PackageImportStore`, tudo ou nada, e SHALL preservar o id dos painéis novos, para que a reimportação apareça como conflito (ADR-028).

#### Scenario: Reimportação do mesmo pacote

- **WHEN** um pacote já importado é analisado de novo no mesmo tenant
- **THEN** os painéis aparecem como conflito, e não como novos

#### Scenario: Arquivo com o mesmo id e outro conteúdo

- **WHEN** o pacote traz um arquivo cujo id já existe no tenant com outro conteúdo
- **THEN** o arquivo é gravado com id novo e os widgets `image` do pacote passam a apontar para ele

#### Scenario: Instalação sem PackageImportStore

- **WHEN** o hospedeiro usa lojas próprias e não fornece `PackageImportStore`
- **THEN** a importação responde `package.import.unavailable` e a análise continua disponível
