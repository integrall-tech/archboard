# RFC-005 — Catálogo de configuração

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 015, 007, 011, 014

## 1. Resumo

Este é o catálogo dos parâmetros do ArchBoard, por nível. Os valores padrão são ponto de partida e podem ser revistos sem mudar código.

## 2. Instalação (`application.yml`, prefixo `archboard.`)

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `schema` | texto | `archboard` | Schema do banco |
| `api-path` | texto | `/api/archboard/v1` | Caminho base da API |
| `locales` | lista | `pt-BR, en-US, es` | Idiomas disponíveis |
| `default-locale` | texto | `pt-BR` | Idioma inicial |
| `stream.transport` | `sse` ou `websocket` | `sse` | Transporte do tempo real até o cliente; `websocket` ainda não implementado (ADR-011, adendo) |
| `stream.grace-period` | duração | `30s` | Espera antes de encerrar assinatura sem espectadores |
| `data.max-rows-ceiling` | inteiro | `50000` | Teto de linhas que um tenant pode configurar |
| `data.timeout-ceiling` | duração | `60s` | Teto de tempo de consulta |
| `data.min-refresh-floor` | duração | `10s` | Piso do intervalo de atualização |
| `cache.store` | `memory`, `redis` ou `custom` | `memory` | Onde fica o cache |
| `assets.store` | `database`, `disk`, `s3` ou `custom` | `database` | Onde ficam imagens e fontes: `database` no banco do ArchBoard; `custom` é loja do hospedeiro. `disk` e `s3` ainda não existem e impedem a subida (RFC-003, seção 4) |
| `assets.max-size` | tamanho | `5MB` | Tamanho máximo por arquivo |
| `packages.max-size` | tamanho | `50MB` | Tamanho máximo do pacote importado |
| `packages.max-entries` | inteiro | `1000` | Entradas no ZIP do pacote (ADR-012, adendo) |
| `packages.max-uncompressed-size` | tamanho | `200MB` | Tamanho do pacote descompactado (ADR-012, adendo) |
| `packages.max-compression-ratio` | inteiro | `100` | Taxa de compressão máxima por entrada do pacote (ADR-012, adendo) |
| `server.jwt.issuers` | lista | vazia | URLs dos emissores de JWT aceitos pelo `archboard-server`; as chaves vêm do JWKS da descoberta OIDC de cada um (ADR-027). Vazia: nenhum token é aceito |
| `server.jwt.audience` | texto | — | Público (`aud`) que o token precisa trazer; sem valor, o público não é conferido (ADR-027) |
| `server.oidc.issuer` | texto | — | Provedor OIDC do login da aplicação web do modo serviço (ADR-027) |
| `server.oidc.client-id` | texto | — | Cliente público da aplicação web no provedor OIDC (ADR-027) |
| `embed.signing-key` | texto, por variável de ambiente | — | Chave que assina os tokens de incorporação; secreta (ADR-027) |
| `embed.token-ttl` | duração | `10m` | Validade do token de incorporação (ADR-027) |
| `security.block-private-hosts` | booleano | `true` | Bloqueia endereços privados e de metadados nas conexões HTTP, WebSocket e MQTT (ADR-025) |
| `http.max-response-size` | tamanho | `5MB` | Tamanho máximo da resposta de um dataset `http` |
| `assistant.available` | booleano | `true` | Se a IA existe na instalação. Com ela ligada, o assistente funciona para o tenant com bean `DesignAssistant` do hospedeiro, ou com o módulo `archboard-assistant` e uma chave: a conexão `llm` do tenant (`assistant.connection`) ou `assistant.api-key` (ADR-026 e adendo) |
| `assistant.api-key` | texto, por variável de ambiente | — | Chave do provedor de modelo da implementação padrão, para os tenants sem conexão `llm` própria; secreta, nunca sai do servidor (ADR-026 e adendo) |
| `assistant.base-url` | texto | `https://openrouter.ai/api/v1` | Endereço da API compatível com a da OpenAI, por exemplo um proxy da empresa (ADR-026) |
| `assistant.default-provider` | texto | `openrouter` | Provedor oferecido aos tenants (ADR-026) |
| `assistant.default-model` | texto | `anthropic/claude-haiku-5.5` | Modelo padrão da instalação (ADR-026) |
| `assistant.models` | lista | `anthropic/claude-haiku-5.5, google/gemini-2.5-flash-lite` | Modelos que o tenant pode escolher em `assistant.model` quando usa a chave da instalação; com conexão própria, vale qualquer modelo do provedor (ADR-026 e adendo) |
| `audit.retention-days` | inteiro | `365` | Retenção da auditoria |
| `settings.provider` | `table` ou `custom` | `table` | Origem dos parâmetros de tenant |
| `settings.cache-ttl` | duração | `30s` | Cache dos parâmetros de tenant |
| `tenant-defaults.<chave>` | conforme a chave | — | Troca o padrão de uma chave de tenant para toda a instalação |
| `secrets.cipher` | `aes-gcm` ou `custom` | `aes-gcm` | Cifra dos segredos de conexão (`SecretCipher`) |
| `secrets.master-key` | texto, por variável de ambiente | — | Chave da cifra padrão, com identificador para rotação; sem ela, criar conexão com segredo é recusado |
| `data.pool.max-size` | inteiro | `5` | Conexões por conexão de dataset; não se aplica a DataSource do hospedeiro |
| `data.pool.idle-timeout` | duração | `5m` | Tempo ocioso antes de fechar conexão do pool |
| `data.max-list-size` | inteiro | `1000` | Tamanho máximo da lista `IN` de atributo de escopo do tipo lista, em bancos que não são PostgreSQL; acima dele a execução é recusada |
| `schedule.available` | booleano | `false` | Se o envio agendado existe na instalação (ADR-031) |
| `schedule.poll-interval` | duração | `1m` | Intervalo da verificação de agendas vencidas (ADR-031) |
| `schedule.history-days` | inteiro | `180` | Retenção do histórico de envios (ADR-031) |
| `render.chromium-path` | texto | — | Caminho do Chromium usado pela implementação padrão do `DashboardRenderer`; sem ele, a implementação padrão não sobe (ADR-031) |
| `render.page-url` | texto | — | Endereço da rota do hospedeiro com o `DashboardSnapshot`, chamado pelo Chromium da instalação (ADR-031) |
| `render.timeout` | duração | `60s` | Tempo máximo de um desenho, e validade do tíquete de desenho (ADR-031) |
| `render.max-concurrent` | inteiro | `2` | Desenhos ao mesmo tempo por instância (ADR-031) |

## 3. Tenant (`tenant_setting`)

### Dados

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `datasets.authoring` | `platform` ou `tenant-admin` | `platform` | Quem pode criar e alterar datasets |
| `datasets.allowed-types` | lista | `sql, http, provider, static, stream` | Tipos de dataset permitidos |
| `data.max-rows` | inteiro | `5000` | Linhas por consulta |
| `data.timeout` | duração | `15s` | Tempo por consulta |
| `data.min-refresh` | duração | `30s` | Menor intervalo de atualização de painel |
| `data.default-cache-ttl` | duração | `5m` | Cache quando o dataset não define |
| `data.require-readonly-user` | booleano | `true` | Recusa conexão PostgreSQL cujo usuário tem privilégio de escrita |
| `http.allowed-hosts` | lista | vazia | Hosts que as conexões HTTP, WebSocket e MQTT podem chamar (ADR-025) |
| `stream.max-subscriptions` | inteiro | `20` | Assinaturas simultâneas |
| `stream.max-messages-per-second` | inteiro | `10` | Mensagens entregues por segundo, por dataset |

### Editor e layout

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `layout.modes-enabled` | lista | `grid, canvas` | Modos de layout disponíveis |
| `layout.grid.columns` | inteiro | `24` | Colunas da grade em painéis novos |
| `layout.grid.row-height` | inteiro | `16` | Altura da linha em pixels |
| `layout.grid.gap` | inteiro | `8` | Espaçamento em pixels |
| `layout.grid.breakpoints` | mapa | `lg 1200, md 996, sm 768, xs 480` | Larguras de quebra |
| `layout.canvas.presets` | lista | `1920x1080, 3840x2160, 1080x1920` | Tamanhos de tela oferecidos |
| `layout.canvas.snap` | inteiro | `8` | Distância de encaixe em pixels |
| `editor.undo-steps` | inteiro | `100` | Passos de desfazer |
| `editor.autosave` | duração | `5s` | Espera antes do salvamento automático |
| `widgets.enabled-types` | lista | `*` | Tipos de widget disponíveis na biblioteca |
| `widgets.iframe-allowed-origins` | lista | vazia | Origens aceitas pelo widget `iframe`: cada item é `https://host[:porta]`, sem caminho; outro formato é recusado ao gravar. Vai também aos parâmetros do visualizador |
| `embed.allowed-origins` | lista | vazia | Origens que podem incorporar os painéis do tenant em iframe (`frame-ancestors`, ADR-027) |
| `theme.default-scheme` | `light`, `dark` ou `inherit` | `inherit` | Esquema de painéis novos |
| `theme.palettes` | lista | paleta padrão | Paletas categóricas do tenant |
| `maps.geojson` | lista de recursos | UF e municípios do Brasil | Recortes geográficos disponíveis |

### Interações e IA

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `blueprint.enabled` | booleano | `true` | Liga o blueprint |
| `blueprint.max-steps` | inteiro | `200` | Passos por disparo |
| `blueprint.max-expression-depth` | inteiro | `32` | Profundidade de expressão |
| `blueprint.max-expression-ops` | inteiro | `10000` | Operações por avaliação de expressão (ADR-008, adendo) |
| `blueprint.max-list-size` | inteiro | `1000` | Tamanho de lista criada ou percorrida por uma expressão (ADR-008, adendo) |
| `blueprint.navigate-routes` | lista | vazia | Rotas do hospedeiro aceitas pelo nó de navegação |
| `assistant.enabled` | booleano | `true` | Liga o assistente |
| `assistant.provider` | texto | o da instalação | Provedor de modelo |
| `assistant.connection` | texto | vazio | Conexão `llm` do tenant com a chave do provedor; vazio usa `assistant.api-key` da instalação (ADR-026, adendo) |
| `assistant.model` | texto | o da instalação | Modelo |
| `assistant.max-tokens-per-message` | inteiro | `20000` | Orçamento de tokens |
| `assistant.max-tool-calls` | inteiro | `12` | Chamadas de ferramenta por mensagem |
| `assistant.send-data-samples` | booleano | `false` | Permite enviar amostras de dados ao modelo |
| `assistant.max-sample-rows` | inteiro | `5` | Linhas por dataset enviadas como amostra, quando o envio está ligado; mínimo 1, e acima de 20 vale 20, o teto da prévia de dataset que lê as amostras (ADR-009, adendo) |

### Publicação, pacotes e app

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `publish.self-publish` | booleano | `false` | Autor publica sem o papel de publicador |
| `publish.slots` | lista | vazia | Locais de exibição que o hospedeiro oferece |
| `display.token-max-days` | inteiro | `90` | Validade máxima de link de telão |
| `export.image.enabled` | booleano | `true` | Exportar painel como imagem |
| `templates.product-enabled` | booleano | `true` | Mostra os templates do produto |
| `packages.import-enabled` | booleano | `true` | Permite importar pacotes |
| `packages.export-enabled` | booleano | `true` | Permite exportar pacotes |
| `mobile.unsupported-widget` | `notice`, `hide` ou `webview` | `notice` | O que o app faz com widget sem versão nativa |
| `mobile.offline-cache` | booleano | `true` | Guarda a última publicação e os últimos dados no aparelho |

### Envio agendado (ADR-031)

| Chave | Tipo | Padrão | Efeito |
| --- | --- | --- | --- |
| `schedule.enabled` | booleano | `false` | Liga o envio agendado no tenant; só vale com `schedule.available` ligado na instalação |
| `schedule.timezone` | texto (fuso IANA) | `America/Sao_Paulo` | Fuso das horas das agendas do tenant |
| `schedule.formats` | lista (`png`, `pdf`) | `png, pdf` | Formatos que a agenda pode usar |
| `schedule.open-url` | texto | vazio | Endereço para abrir o painel na mensagem, com `{dashboardId}` e `{releaseId}`; vazio impede criar agenda |
| `schedule.max-per-tenant` | inteiro | `20` | Agendas ativas por tenant |
| `schedule.max-recipients` | inteiro | `500` | Destinatários por ocorrência, somando os grupos; acima disso a ocorrência falha com o código e não envia |
| `schedule.max-attempts` | inteiro | `3` | Tentativas por ocorrência e por desenho; mínimo 1, máximo 10 |
| `schedule.retry-interval` | duração | `10m` | Espera entre tentativas; mínimo 1 minuto |
| `render.viewport-width` | inteiro | `1280` | Largura do desenho de painel em grade, em pixels; o painel em canvas usa o próprio tamanho |

## 4. Painel (JSON)

Já descritos na RFC-003: modo de layout, tamanho de canvas, tema, paleta, fundo, intervalo de atualização, variáveis, filtros. O intervalo de atualização respeita `data.min-refresh`; o modo respeita `layout.modes-enabled`.

## 5. Interface `SettingsProvider`

```java
public interface SettingsProvider {
    <T> T get(String tenantId, SettingKey<T> key);      // já com o padrão aplicado
    Map<String, Object> all(String tenantId);
    void set(String tenantId, SettingKey<?> key, Object value, Scope actor);
}
```

A implementação padrão lê `tenant_setting`, mantém cache curto e publica evento de alteração. O hospedeiro pode fornecer a sua.

## 6. API e tela

- `GET /settings` devolve o catálogo com chave, tipo, padrão, faixa, valor atual e origem (padrão, tenant ou instalação).
- `PUT /settings/{chave}` altera um parâmetro de tenant; exige `DASH_ADMIN`.
- `GET /settings/effective` devolve só os valores efetivos que o editor usa (grupo "Editor e layout", `data.min-refresh`, `export.image.enabled`, `publish.self-publish`, `publish.slots`, `blueprint.enabled`, `blueprint.navigate-routes`, os três limites das expressões e `assistant.enabled`), para quem pode editar painéis, sem chaves secretas (ADR-023 e adendo).
- `GET /settings/viewer` devolve os valores efetivos que o visualizador usa (`export.image.enabled`, `mobile.offline-cache`, `blueprint.enabled`, `blueprint.max-steps` e os três limites das expressões), para quem pode ver painéis, sem chaves secretas (ADR-023, adendos). O telão lê os mesmos valores em `GET /display/settings` (ADR-024, adendo).
- A tela de parâmetros é gerada do catálogo, agrupada como nas tabelas acima. Ver a tela `tenant-settings` do protótipo.

## 7. Regras

0. Ordem de resolução de uma chave de tenant: valor do tenant, `archboard.tenant-defaults.<chave>` da instalação, padrão do catálogo. O resultado fica sempre dentro do teto. Pares de teto: `data.max-rows` com `data.max-rows-ceiling`, `data.timeout` com `data.timeout-ceiling`, `data.min-refresh` com `data.min-refresh-floor`.
1. Chave desconhecida é recusada.
2. Valor fora da faixa ou acima do teto da instalação é recusado, e a mensagem cita o limite.
3. Reduzir um limite não altera painéis existentes; a validação de publicação passa a apontar os que excedem.
4. Desligar um recurso (blueprint, assistente, tipo de widget) esconde o recurso no editor; painéis publicados que o usam continuam funcionando, salvo no caso do assistente, que para de responder.
