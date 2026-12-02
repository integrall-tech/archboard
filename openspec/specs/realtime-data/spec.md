# realtime-data Specification

## Purpose
Datasets que vêm de fora do banco: chamadas HTTP feitas pelo servidor e tempo real por WebSocket ou MQTT, com ponte no servidor e canal SSE até o navegador. Conexões com tipo e segredo cifrado, hosts permitidos e bloqueio de endereços privados, escopo aplicado a cada mensagem, limites por tenant e prévia para quem gere datasets (ADR-011, ADR-025, RFC-002). Criada pelo pacote `add-http-and-stream-datasets`.

## Requirements

### Requirement: Dataset HTTP executado no servidor

O núcleo SHALL executar datasets `http` a partir do servidor, apenas contra hosts da lista permitida do tenant, e MUST bloquear endereços privados e de metadados de nuvem.

#### Scenario: Host permitido

- **WHEN** um dataset `http` aponta para um host da lista do tenant
- **THEN** o núcleo chama a API, aplica o `resultPath` e devolve as linhas mapeadas

#### Scenario: Endereço privado

- **WHEN** um administrador salva um dataset `http` cujo host resolve para endereço privado
- **THEN** o núcleo recusa a gravação

#### Scenario: Redirecionamento para fora da lista

- **WHEN** a API responde com redirecionamento para um host não permitido
- **THEN** o núcleo não segue o redirecionamento e devolve erro ao widget

#### Scenario: Método de escrita

- **WHEN** um administrador salva um dataset `http` com método `PUT`, `PATCH` ou `DELETE`
- **THEN** o núcleo recusa a gravação; só `GET` e `POST` são aceitos

#### Scenario: Host vindo de variável

- **WHEN** a definição de um dataset `http` tenta mudar o host por variável
- **THEN** a chamada usa sempre o host da URL base da conexão, e o valor da variável só entra no caminho, na query, nos cabeçalhos ou no corpo

### Requirement: Conexões de saída com tipo

O sistema SHALL guardar conexões de dataset com tipo `jdbc`, `http`, `websocket` ou `mqtt`, e MUST aplicar a todas as de saída a lista de hosts permitidos do tenant e o bloqueio de endereços privados e de metadados (ADR-025).

#### Scenario: Broker em endereço privado

- **WHEN** um administrador grava uma conexão `mqtt` cujo host resolve para endereço privado, com o bloqueio ligado na instalação
- **THEN** o núcleo recusa a gravação

#### Scenario: Protocolo sem módulo

- **WHEN** a instalação não tem o módulo `archboard-mqtt` e um administrador grava um dataset `stream` de MQTT
- **THEN** o núcleo recusa com `dataset.stream.protocol-unavailable`

### Requirement: Segredos nunca saem do servidor

O sistema SHALL guardar segredos de conexão cifrados e MUST NOT devolvê-los em nenhuma resposta de API nem em pacotes exportados.

#### Scenario: Leitura de conexão

- **WHEN** um administrador abre uma conexão existente
- **THEN** a resposta indica que o segredo está definido, sem o valor

### Requirement: Tempo real por ponte no servidor

O sistema SHALL manter no servidor as conexões a WebSocket e MQTT externos e entregar as mensagens ao navegador por um canal próprio autenticado.

#### Scenario: Telão com MQTT

- **WHEN** um widget usa um dataset `stream` de MQTT
- **THEN** o navegador abre apenas o canal SSE do servidor
- **AND** nenhum endereço ou credencial do broker aparece no tráfego do navegador

#### Scenario: Assinatura compartilhada

- **WHEN** dez espectadores abrem o mesmo painel
- **THEN** o servidor mantém uma única assinatura no broker para aquele dataset

#### Scenario: Estado ao conectar

- **WHEN** um espectador abre o canal de um dataset `replace` que já recebeu mensagens
- **THEN** o primeiro evento traz a última mensagem, filtrada pelo escopo dele

#### Scenario: Canal só para widget do painel

- **WHEN** o navegador abre o canal de um dataset que nenhum widget do painel informado usa
- **THEN** o núcleo recusa o canal sem assinar a origem

#### Scenario: Credencial no cabeçalho

- **WHEN** o visualizador abre o canal de tempo real
- **THEN** a autenticação vai no cabeçalho `Authorization`, como nas outras chamadas, e a retomada envia `Last-Event-ID`

#### Scenario: Sem espectadores

- **WHEN** o último espectador fecha o painel
- **THEN** o servidor encerra a assinatura após o tempo de carência

### Requirement: Escopo aplicado a cada mensagem

O núcleo SHALL aplicar o filtro de escopo do dataset a cada mensagem antes de enviá-la ao navegador.

#### Scenario: Mensagem de outro tenant

- **WHEN** chega ao tópico uma mensagem marcada com outro tenant
- **THEN** ela não é enviada aos espectadores deste tenant

### Requirement: Modos de entrega

O visualizador SHALL aplicar mensagens no modo `replace`, substituindo os dados do widget, ou `append`, acrescentando ao final e descartando o que excede a janela.

#### Scenario: Janela cheia

- **WHEN** um dataset `append` com janela de 60 pontos recebe o ponto 61
- **THEN** o widget mostra os 60 pontos mais recentes

### Requirement: Limites por tenant

O sistema SHALL limitar assinaturas simultâneas e mensagens por segundo por tenant e, acima do limite, amostrar as mensagens e sinalizar o widget.

#### Scenario: Assinaturas acima do limite

- **WHEN** um tenant já tem `stream.max-subscriptions` datasets `stream` com espectadores e um novo canal é aberto para outro dataset
- **THEN** o núcleo recusa o canal com `stream.limit.subscriptions` (429)

#### Scenario: Excesso de mensagens

- **WHEN** um tópico envia mais mensagens por segundo que o limite
- **THEN** o servidor entrega uma amostra dentro do limite e o widget mostra o indicador de amostragem

### Requirement: Prévia de dataset

O núcleo SHALL oferecer a quem gere datasets a prévia de um dataset gravado, com o escopo de quem pede: até 20 linhas, sem cache, para os tipos que respondem em `/data`, e as mensagens que chegam enquanto a prévia está aberta, para `stream`. A prévia MUST ser auditada como `data.preview`.

#### Scenario: Testar um dataset http

- **WHEN** um administrador de datasets pede a prévia de um dataset `http` gravado
- **THEN** o núcleo chama a API e devolve até 20 linhas mapeadas, ou o erro da chamada com o código dele

#### Scenario: Prévia de tempo real

- **WHEN** um administrador de datasets abre a prévia de um dataset `stream`
- **THEN** recebe as mensagens que chegam, filtradas pelo escopo dele, pelo mesmo canal de eventos do visualizador

#### Scenario: Sem permissão de gerir datasets

- **WHEN** um usuário que só vê painéis pede a prévia de um dataset
- **THEN** o núcleo recusa com 403, sem executar o dataset
