# scheduled-delivery Specification

## Purpose
Envio agendado de painéis publicados, em imagem ou PDF, a grupos de destinatários do hospedeiro: agenda por painel no fuso do tenant, desenho no servidor com o escopo de cada destinatário, tíquete de desenho, entrega pelo canal do produto, execução única por ocorrência, repetição limitada e histórico sem conteúdo (ADR-031). Criada pelo pacote `add-scheduled-delivery`.

## Requirements

### Requirement: Disponibilidade do envio agendado

O envio agendado SHALL existir no tenant só quando `schedule.available` estiver ligado na instalação, `schedule.enabled` estiver ligado no tenant e o hospedeiro fornecer `RecipientDirectory`, `UserScopeResolver`, `DeliveryChannel` e um `DashboardRenderer`. `/settings/effective` MUST informar essa disponibilidade, e as rotas `/schedules` MUST recusar o uso quando ela faltar.

#### Scenario: Hospedeiro sem canal

- **WHEN** os dois parâmetros estão ligados, mas o hospedeiro não fornece `DeliveryChannel`
- **THEN** `/settings/effective` informa a agenda como indisponível, e a lista de painéis não mostra "Agendar envio"

### Requirement: Agenda por painel

O núcleo SHALL guardar agendas por painel do tenant, com frequência diária, semanal ou mensal (dia 1 a 28 ou último dia), hora e minuto no fuso `schedule.timezone`, formato entre os de `schedule.formats`, um ou mais grupos do `RecipientDirectory`, um canal do `DeliveryChannel` e estado ativa ou pausada. A agenda MUST ser recusada sem `schedule.open-url` preenchido ou acima de `schedule.max-per-tenant` agendas ativas. Cada ocorrência MUST enviar a publicação vigente do painel naquele momento.

#### Scenario: Hora no fuso do tenant

- **WHEN** o tenant tem `schedule.timezone` `America/Sao_Paulo` e a agenda é diária às 07:00
- **THEN** a próxima ocorrência é 07:00 no horário de São Paulo, 10:00 UTC

#### Scenario: Último dia do mês

- **WHEN** a agenda é mensal no último dia, às 18:00
- **THEN** em fevereiro de 2027 a ocorrência é no dia 28, e em março no dia 31

#### Scenario: Painel sem publicação

- **WHEN** chega a ocorrência de uma agenda cujo painel não tem publicação vigente
- **THEN** nada é enviado, e o histórico registra a ocorrência como pulada com o código `schedule.no-release`

#### Scenario: Agenda pausada

- **WHEN** a agenda está pausada no horário da ocorrência
- **THEN** nada é enviado nem registrado, e a ocorrência seguinte é calculada ao retomar

### Requirement: Destinatários com o próprio escopo

Para cada ocorrência, o núcleo SHALL obter os membros dos grupos pelo `RecipientDirectory`, montar o escopo de cada um pelo `UserScopeResolver` e conferir, como o visualizador, se ele pode ver a publicação. Quem não pode MUST NOT receber. O painel SHALL ser desenhado com o escopo do destinatário; destinatários com escopo idêntico (tenant, papéis e atributos) MAY compartilhar um desenho, exceto quando um dataset da publicação usar `:scope.userId`. Acima de `schedule.max-recipients` destinatários, a ocorrência MUST falhar com `schedule.too-many-recipients` sem enviar.

#### Scenario: Dois grupos de revendas

- **WHEN** a agenda envia um painel ao grupo da revenda A e ao grupo da revenda B, e o escopo de cada grupo tem o atributo `revenda` diferente
- **THEN** são feitos dois desenhos, e cada grupo recebe só o desenho com os dados da sua revenda

#### Scenario: Membro sem acesso à publicação

- **WHEN** um membro do grupo não está entre os destinos da publicação
- **THEN** ele não recebe o envio, e o histórico conta só os destinatários que receberam

#### Scenario: Usuário desconhecido

- **WHEN** o `UserScopeResolver` não reconhece um membro do grupo
- **THEN** esse membro não recebe, e os demais recebem normalmente

### Requirement: Tíquete de desenho

O núcleo SHALL criar, para cada desenho, um tíquete opaco e aleatório guardado no `CacheStore` com a publicação e o escopo do destinatário, válido por `render.timeout` e apagado ao fim do desenho. O tíquete SHALL ser aceito com `Authorization: Render` só em `/display/release`, `/display/settings`, `/display/data` e `/display/streams/{dataset}`, limitado à publicação dele e aplicando o escopo dele. Qualquer outra rota MUST recusá-lo.

#### Scenario: Tíquete em outra rota

- **WHEN** uma chamada a `/dashboards` traz `Authorization: Render` com um tíquete válido
- **THEN** a chamada é recusada como não autenticada

#### Scenario: Tíquete usado depois do desenho

- **WHEN** o desenho terminou e o mesmo tíquete é usado em `/display/data`
- **THEN** a chamada é recusada, e o dataset não é executado

### Requirement: Entrega pelo canal do hospedeiro

O núcleo SHALL entregar cada desenho pelo `DeliveryChannel` da agenda, com o arquivo, o título do painel, o link montado com `schedule.open-url`, os identificadores dos destinatários e o idioma de cada um. O ArchBoard MUST NOT guardar endereço, número ou credencial de envio.

#### Scenario: Link para abrir o painel

- **WHEN** `schedule.open-url` vale `https://erp.exemplo/paineis/{dashboardId}` e o painel é `d1`
- **THEN** a entrega leva o link `https://erp.exemplo/paineis/d1`

### Requirement: Uma execução por ocorrência

Com várias instâncias do hospedeiro, cada ocorrência SHALL ser executada por uma instância só, reservada no banco. Depois de uma parada, só a ocorrência vencida mais recente MUST ser enviada; as anteriores ficam no histórico como puladas.

#### Scenario: Duas instâncias

- **WHEN** duas instâncias verificam ao mesmo tempo a mesma agenda vencida
- **THEN** só uma envia, e o histórico tem uma linha por desenho

#### Scenario: Instalação parada

- **WHEN** a instalação volta depois de perder três ocorrências diárias
- **THEN** só a mais recente é enviada, e as duas anteriores ficam como puladas

### Requirement: Repetição limitada

Uma falha de desenho ou de entrega SHALL ser repetida depois de `schedule.retry-interval`, até `schedule.max-attempts` tentativas por ocorrência e por desenho. Depois disso, o desenho MUST ficar como falha, sem nova tentativa até a ocorrência seguinte.

#### Scenario: Canal fora do ar

- **WHEN** `schedule.max-attempts` vale 3 e o canal falha nas três tentativas
- **THEN** o histórico tem três tentativas com o código da falha, a última como `failed`, e não há quarta tentativa

### Requirement: Histórico sem conteúdo

Cada tentativa de cada desenho SHALL gerar uma linha de histórico com tenant, agenda, ocorrência prevista, início e fim, publicação e versão, grupo, quantidade de destinatários, tentativa, resultado (`sent`, `partial`, `failed` ou `skipped`) e código do erro. O histórico MUST NOT guardar o arquivo, o escopo, endereços nem a lista de usuários, e SHALL ser apagado depois de `schedule.history-days`.

#### Scenario: Consulta do histórico

- **WHEN** um publicador abre o histórico de uma agenda
- **THEN** vê as ocorrências com resultado e código, sem nenhum dado dos painéis nem dos destinatários

### Requirement: Rotas e permissão da agenda

O núcleo SHALL oferecer `/schedules` para listar, criar, ler, alterar, pausar, retomar e excluir agendas, `/schedules/{id}/deliveries` para o histórico e `/schedules/options` para os grupos, os canais e os formatos liberados, sempre no tenant do escopo. Todas MUST exigir a ação `SCHEDULE` sobre o painel, concedida a `DASH_PUBLISHER` na implementação padrão por papéis. Criar, alterar, pausar, retomar e excluir uma agenda, e cada envio, SHALL ir para a auditoria.

#### Scenario: Autor sem permissão de agendar

- **WHEN** um usuário só com `DASH_AUTHOR` tenta criar uma agenda
- **THEN** a API responde 403 e nada é gravado

#### Scenario: Agenda de outro tenant

- **WHEN** um publicador do tenant A pede a agenda de um painel do tenant B pelo identificador
- **THEN** a API responde como se a agenda não existisse

### Requirement: Agendas na lista de painéis

O pacote React SHALL exportar `DashboardSchedules`, com as agendas de um painel, o formulário de criação e alteração e o histórico, e a lista de painéis SHALL mostrar a ação "Agendar envio" quando a agenda estiver disponível no tenant e o usuário puder agendar, conforme o protótipo.

#### Scenario: Agenda indisponível

- **WHEN** `schedule.enabled` está desligado no tenant
- **THEN** a lista de painéis não mostra "Agendar envio"
