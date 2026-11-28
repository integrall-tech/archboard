## ADDED Requirements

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

#### Scenario: Excesso de mensagens

- **WHEN** um tópico envia mais mensagens por segundo que o limite
- **THEN** o servidor entrega uma amostra dentro do limite e o widget mostra o indicador de amostragem
