## ADDED Requirements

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
