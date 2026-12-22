## MODIFIED Requirements

### Requirement: Destinatários com o próprio escopo

Para cada ocorrência, o núcleo SHALL obter os membros dos grupos pelo `RecipientDirectory`, montar o escopo de cada um pelo `UserScopeResolver` e conferir, como o visualizador, se ele pode ver a publicação. Quem não pode MUST NOT receber.

O idioma de cada destinatário SHALL vir de `RecipientDirectory.locale`:
- vale o idioma que está em `locales`, conferido primeiro pelo código inteiro e depois só pela língua;
- sem idioma, ou com um idioma fora da lista, SHALL valer `default-locale`.

O painel SHALL ser desenhado com o escopo e o idioma do destinatário. Destinatários com o mesmo escopo (tenant, papéis e atributos) e o mesmo idioma MAY compartilhar um desenho, exceto quando um dataset da publicação usar `:scope.userId`.

Acima de `schedule.max-recipients` destinatários, a ocorrência MUST falhar com `schedule.too-many-recipients` sem enviar.

#### Scenario: Dois grupos de revendas

- **WHEN** a agenda envia um painel ao grupo da revenda A e ao grupo da revenda B, e o escopo de cada grupo tem o atributo `revenda` diferente
- **THEN** são feitos dois desenhos, e cada grupo recebe só o desenho com os dados da sua revenda

#### Scenario: Mesmo escopo, idiomas diferentes

- **WHEN** duas pessoas com o mesmo escopo recebem o mesmo painel, uma em `pt-BR` e outra em `es`
- **THEN** são feitos dois desenhos, cada um no idioma de quem o recebe

#### Scenario: Idioma não informado

- **WHEN** o `RecipientDirectory` não informa o idioma de um destinatário e `default-locale` vale `pt-BR`
- **THEN** o desenho e a entrega desse destinatário usam `pt-BR`

#### Scenario: Idioma só pela língua

- **WHEN** o `RecipientDirectory` informa `es-AR` e `locales` vale `pt-BR, en-US, es`
- **THEN** vale `es`

#### Scenario: Membro sem acesso à publicação

- **WHEN** um membro do grupo não está entre os destinos da publicação
- **THEN** ele não recebe o envio, e o histórico conta só os destinatários que receberam

#### Scenario: Usuário desconhecido

- **WHEN** o `UserScopeResolver` não reconhece um membro do grupo
- **THEN** esse membro não recebe, e os demais recebem normalmente

### Requirement: Tíquete de desenho

O núcleo SHALL criar, para cada desenho, um tíquete opaco e aleatório. O tíquete SHALL ficar guardado no `CacheStore` com a publicação e o escopo do destinatário, valer por `render.timeout` e ser apagado ao fim do desenho.

O tíquete SHALL ser aceito com `Authorization: Render` só em `/display/release`, `/display/settings`, `/display/data`, `/display/streams/{dataset}` e `/display/assets/{id}`, limitado à publicação dele e aplicando o escopo dele. Em `/display/assets/{id}`, SHALL valer só para os arquivos que os widgets `image` da publicação do tíquete referenciam, no tenant do tíquete. Qualquer outra rota MUST recusá-lo.

#### Scenario: Tíquete em outra rota

- **WHEN** uma chamada a `/dashboards` traz `Authorization: Render` com um tíquete válido
- **THEN** a chamada é recusada como não autenticada

#### Scenario: Tíquete usado depois do desenho

- **WHEN** o desenho terminou e o mesmo tíquete é usado em `/display/data`
- **THEN** a chamada é recusada, e o dataset não é executado

#### Scenario: Imagem da publicação

- **WHEN** o desenho pede, com o tíquete, o arquivo que um widget `image` da publicação referencia
- **THEN** o arquivo é devolvido

#### Scenario: Arquivo fora da publicação

- **WHEN** o desenho pede, com o tíquete, um arquivo do tenant que nenhum widget da publicação referencia
- **THEN** a chamada responde como recurso não encontrado

### Requirement: Entrega pelo canal do hospedeiro

O núcleo SHALL entregar cada desenho pelo `DeliveryChannel` da agenda, com o arquivo, o título do painel, o link montado com `schedule.open-url`, os identificadores dos destinatários e o idioma de cada um, escolhido como no requisito "Destinatários com o próprio escopo". O ArchBoard MUST NOT guardar endereço, número ou credencial de envio.

#### Scenario: Link para abrir o painel

- **WHEN** `schedule.open-url` vale `https://erp.exemplo/paineis/{dashboardId}` e o painel é `d1`
- **THEN** a entrega leva o link `https://erp.exemplo/paineis/d1`

#### Scenario: Idioma na entrega

- **WHEN** o destinatário tem o idioma `es`
- **THEN** a entrega leva `es` como o idioma dele, e o canal escolhe o texto da mensagem por esse idioma

### Requirement: Histórico sem conteúdo

Cada tentativa de cada desenho SHALL gerar uma linha de histórico com:
- tenant, agenda e ocorrência prevista;
- início e fim;
- publicação e versão;
- grupo e quantidade de destinatários;
- tentativa e resultado (`sent`, `partial`, `failed` ou `skipped`);
- código do erro e código de detalhe.

O código de detalhe SHALL ser o código que a página de desenho informou. Ele SHALL ser gravado só quando seguir o formato dos códigos do ArchBoard (letras minúsculas, dígitos, hífen e pontos) e tiver até 100 caracteres; fora disso, MUST ficar vazio.

O histórico MUST NOT guardar o arquivo, o escopo, endereços nem a lista de usuários, e SHALL ser apagado depois de `schedule.history-days`.

#### Scenario: Consulta do histórico

- **WHEN** um publicador abre o histórico de uma agenda
- **THEN** vê as ocorrências com resultado e código, sem nenhum dado dos painéis nem dos destinatários

#### Scenario: Widget sem configuração

- **WHEN** o desenho falha porque um widget do painel pede configuração
- **THEN** o histórico guarda `render.widget-failed` como código do erro e `widget.needs-config` como código de detalhe

#### Scenario: Código fora do formato

- **WHEN** a página de desenho informa um texto que não segue o formato dos códigos
- **THEN** o código de detalhe fica vazio, e o código do erro continua `render.widget-failed`

### Requirement: Agendas na lista de painéis

O pacote React SHALL exportar `DashboardSchedules`, com as agendas de um painel, o formulário de criação e alteração e o histórico, que mostra o código do erro e o código de detalhe. A lista de painéis SHALL mostrar a ação "Agendar envio" quando a agenda estiver disponível no tenant e o usuário puder agendar, conforme o protótipo.

#### Scenario: Agenda indisponível

- **WHEN** `schedule.enabled` está desligado no tenant
- **THEN** a lista de painéis não mostra "Agendar envio"

#### Scenario: Detalhe no histórico

- **WHEN** um envio falhou com `render.widget-failed` e o detalhe `widget.needs-config`
- **THEN** a linha do histórico mostra os dois códigos
