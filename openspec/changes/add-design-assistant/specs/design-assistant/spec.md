## ADDED Requirements

### Requirement: Alterações da IA só com confirmação

O assistente SHALL entregar toda alteração como patch em rascunho, e o sistema MUST NOT aplicar um patch sem a confirmação do autor.

#### Scenario: Aceitar o rascunho

- **WHEN** o autor aceita um rascunho com três widgets novos
- **THEN** os três widgets entram no painel e um único desfazer remove os três

#### Scenario: Descartar

- **WHEN** o autor descarta o rascunho
- **THEN** o painel permanece como estava antes do pedido

### Requirement: Patch validado pelo núcleo

O núcleo SHALL validar cada patch contra o esquema do painel, os tipos de widget registrados e os datasets visíveis ao usuário, antes de o designer exibi-lo.

#### Scenario: Dataset inexistente

- **WHEN** o agente propõe um widget ligado a um dataset que não existe no tenant
- **THEN** o núcleo recusa o patch e devolve o erro ao agente, que corrige ou pergunta ao autor

### Requirement: Agente restrito a metadados

O assistente SHALL receber catálogos, contratos e a estrutura do painel, e MUST NOT receber linhas de dados do tenant, salvo opção explícita do tenant.

#### Scenario: Opção desligada

- **WHEN** o tenant mantém o envio de amostras desligado
- **THEN** nenhuma chamada ao modelo contém valores vindos de datasets

### Requirement: Sem poderes administrativos

O assistente SHALL NOT criar ou alterar datasets, conexões ou publicações.

#### Scenario: Falta um dataset

- **WHEN** o pedido exige um indicador sem dataset no catálogo
- **THEN** o assistente informa qual dataset falta e propõe o painel com o widget em estado sem dados

### Requirement: Implementação trocável

O núcleo SHALL chamar o assistente pela interface `DesignAssistant`, permitindo que o hospedeiro forneça a própria implementação.

#### Scenario: Hospedeiro com runtime próprio

- **WHEN** o hospedeiro registra um bean `DesignAssistant`
- **THEN** o designer usa essa implementação sem mudança no frontend

### Requirement: Desligável e com orçamento por tenant

O sistema SHALL permitir desligar o assistente por tenant e limitar tokens e chamadas de ferramenta por mensagem.

#### Scenario: Assistente desligado

- **WHEN** o tenant desliga o assistente
- **THEN** o botão do assistente não aparece no designer e a API de sessões responde 403

### Requirement: Sessão auditada

O sistema SHALL registrar, para cada mensagem, o pedido, o patch proposto e a decisão do autor.

#### Scenario: Consulta de auditoria

- **WHEN** um administrador consulta a auditoria de um painel
- **THEN** os eventos do assistente aparecem com autor, data, resumo do patch e decisão

### Requirement: Patch restrito ao que o agente pode mudar

O núcleo SHALL aceitar em `updateWidget` só caminhos sob `props.`, `data.`, `style.` e `placement.`, e MUST NOT aceitar a operação `setBlueprint` nesta versão.

#### Scenario: Caminho fora da lista

- **WHEN** o agente propõe `updateWidget` com o caminho `parent.id`
- **THEN** o núcleo recusa o patch com `assistant.patch.path-not-allowed` e devolve o erro ao agente

#### Scenario: Ids provisórios

- **WHEN** o autor aceita um rascunho com os widgets `novo-1` e `novo-2`
- **THEN** os widgets entram no painel com ids definitivos e nenhuma referência aponta para `novo-1` ou `novo-2`

### Requirement: Orçamento por mensagem

O sistema SHALL encerrar a mensagem que passar de `assistant.max-tokens-per-message` ou de `assistant.max-tool-calls`, com o erro `assistant.budget.exceeded`, preservando o rascunho válido já proposto.

#### Scenario: Chamadas de ferramenta demais

- **WHEN** o agente tenta a 13ª chamada de ferramenta com `assistant.max-tool-calls` igual a 12
- **THEN** a mensagem termina com `error` de código `assistant.budget.exceeded`, e o rascunho proposto antes continua no designer

### Requirement: Chave do provedor só no servidor

A chave do provedor de modelo SHALL ficar só na configuração da instalação e MUST NOT aparecer em resposta da API, em log ou em auditoria.

#### Scenario: Instalação sem chave

- **WHEN** a instalação tem o módulo `archboard-assistant` sem `assistant.api-key` e nenhum bean `DesignAssistant` do hospedeiro
- **THEN** o botão do assistente não aparece e a API de sessões responde 403 com `assistant.unavailable`

### Requirement: Amostras de dados limitadas

Com `assistant.send-data-samples` ligado, o sistema SHALL enviar ao modelo no máximo `assistant.max-sample-rows` linhas por dataset, lidas com o escopo do usuário.

#### Scenario: Amostra com escopo

- **WHEN** um vendedor usa o assistente num tenant com o envio de amostras ligado
- **THEN** as linhas de amostra são só as que o escopo desse vendedor permite ver, até o limite do tenant
