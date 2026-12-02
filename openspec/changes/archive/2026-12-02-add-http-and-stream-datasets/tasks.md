# Tasks: add-http-and-stream-datasets

## 0. Especificação

- [x] 0.1 ADR-025 (conectores de saída), adendos ao ADR-011 e ao ADR-024, RFC-002 (seções 3.1, 3.2 e 8), RFC-004 e RFC-005 (`http.max-response-size`)

## 1. Conexões e segredos

- [x] 1.1 Conexão com `kind` (`jdbc`, `http`, `websocket`, `mqtt`) e configuração por tipo; migração `V5`; conexões existentes viram `jdbc`
- [x] 1.2 Segredo por tipo (cabeçalho secreto ou senha) com a cifra da fundação, em repouso e fora da API: a resposta só indica se está definido
- [x] 1.3 Política de saída: `http.allowed-hosts` do tenant e bloqueio de endereços privados e de metadados (IPv4 e IPv6), aplicada na gravação da conexão (ADR-025); antes de cada conexão, pelos clientes (2.4, 3.2 e 3.3)

## 2. Dataset HTTP

- [x] 2.1 Definição: `GET` ou `POST`, caminho e query com variáveis, cabeçalhos, corpo, `resultPath` e `fields`; host só da conexão
- [x] 2.2 Variáveis `{{param}}`, `{{tenantId}}`, `{{userId}}` e `{{scope.<atributo>}}` preenchidas no servidor; `scope.tenant = required` exige `{{tenantId}}`
- [x] 2.3 Subconjunto de JSONPath no núcleo (`$`, `.campo`, `['campo']`, `[n]`, `[*]`)
- [x] 2.4 Cliente com a política de saída antes de cada chamada, tempo limite, `http.max-response-size`, só JSON e sem seguir redirecionamento

## 3. Stream no servidor

- [x] 3.1 Definição: conexão, tópico ou caminho, `format: json`, `mode` `replace` ou `append` com `window`, `tenantField`, `attributeFields` e `fields`
- [x] 3.2 Interface de conector no núcleo; conector WebSocket com `java.net.http`, com reconexão e a política de saída a cada conexão
- [x] 3.3 Módulo `archboard-mqtt` com o HiveMQ MQTT Client, com reconexão e a política de saída a cada conexão; licenças conferidas e registradas no `THIRD_PARTY.md`
- [x] 3.4 Gerenciador de assinaturas: uma por dataset ativo, compartilhada, encerrada após `stream.grace-period` sem espectadores; estado guardado (última mensagem ou janela)
- [x] 3.5 Filtro de escopo por mensagem (tenant e atributo)
- [x] 3.6 Canal SSE `GET /streams/{dataset}` com conferência do widget, estado inicial, eventos `data` e `status`, retomada por `Last-Event-ID`; `stream.transport = websocket` recusado na subida
- [x] 3.7 Canal pelo link de exibição: `GET /display/streams/{dataset}` com `Authorization: Display`
- [x] 3.8 Limites por tenant: `stream.max-subscriptions` (429) e `stream.max-messages-per-second` com amostragem e `sampled`
- [x] 3.9 Spike: medir SSE com 200 espectadores; registrar no ADR-011

## 4. Telas

- [x] 4.1 Protótipo e contrato de telas: formulário de conexão por tipo e de dataset `http` e `stream` no detalhe da tela `datasets`
- [x] 4.2 Conexões por tipo na tela de datasets, com segredo só de escrita
- [x] 4.3 Formulário de dataset `http` com teste e prévia (4.5)
- [x] 4.4 Formulário de dataset `stream` com prévia das mensagens recebidas (4.5)
- [x] 4.5 Rotas de prévia: `POST /datasets/{key}/preview` e `GET /datasets/{key}/preview-stream`, para quem gere datasets, auditadas como `data.preview` (RFC-002, seção 4.1)

## 5. Visualizador

- [x] 5.1 Cliente SSE por `fetch` (cabeçalho `Authorization`, `Last-Event-ID`), um canal por dataset compartilhado entre widgets, também no `DashboardDisplay`
- [x] 5.2 Aplicação de `replace` e `append` aos dados do widget com `acceptsStream`
- [x] 5.3 Indicador de conexão e de amostragem no widget, com reconexão automática

## 6. Testes e exemplo

- [x] 6.1 Recusa de host não permitido, de endereço privado, de redirecionamento e de método de escrita
- [x] 6.2 Isolamento de mensagens entre tenants no mesmo tópico
- [x] 6.3 Queda e retorno do broker (Testcontainers com HiveMQ CE)
- [x] 6.4 Nenhuma resposta de API contém segredo
- [x] 6.5 Exemplo: telão com o contador "Pedidos hoje" atualizado por MQTT, sem credencial do broker no navegador
