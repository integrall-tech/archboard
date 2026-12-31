# ADR-031 — Envio agendado de painéis

- **Status:** Proposto no PR de especificação dos pacotes `add-param-options` e `add-scheduled-delivery`; o merge do PR vale como aceite.
- **Data:** 21/12/2026
- **Decisor:** Edson Martins
- **Altera:** ADR-006 (a exportação em PDF e a exportação agendada saem da lista "fora da v1")
- **Adendo:** 22/12/2026, idioma de quem recebe, imagens no painel enviado e código do erro de desenho no histórico

## Contexto

1. O VendaX Delivery pediu, no pedido ArchBoard-001 (21/12/2026), envio agendado de painéis publicados. Quem lê alguns painéis (devoluções do mês, resumo semanal, cargas paradas) não abre o sistema todo dia. O pedido é de uma função genérica, que sirva a qualquer hospedeiro, sem nada do Delivery no código do ArchBoard.
2. O ADR-006 deixou fora da v1 "exportação em PDF, exportação agendada e alertas por limite". [confirmado]
3. A exportação em imagem que existe roda só no navegador (`html-to-image`, ADR-006 revisado e `export.image.enabled`). O servidor não sabe desenhar um painel. [confirmado]
4. O escopo vem do `ScopeResolver`, a partir de uma requisição (RFC-001, seção 3). Um envio agendado não tem requisição nem usuário logado. [confirmado]
5. O link de exibição do telão (ADR-024) já abre uma publicação sem sessão, limitado a ela, mas com escopo sintético sem papéis e criado por quem publica. A incorporação (ADR-027) usa o escopo do usuário, mas só existe no modo serviço e depende de `embed.signing-key`. [confirmado]
6. No modo embarcado, o ArchBoard não serve páginas: o hospedeiro serve a rota do telão com o `DashboardDisplay` (ADR-024, consequências). [confirmado]
7. O tenant não tem fuso horário no catálogo (RFC-005). [confirmado]

## Decisão

1. **Agenda por painel.** Uma agenda pertence a um painel do tenant e envia a publicação vigente no momento de cada ocorrência.
   - Frequência diária, semanal (dia da semana) ou mensal (dia 1 a 28, ou o último dia), com hora e minuto no fuso `schedule.timezone` do tenant. As mudanças de horário de verão seguem as regras do `java.time`.
   - Formato `png` ou `pdf`, entre os liberados em `schedule.formats`. A mensagem leva sempre o link para abrir o painel, montado com `schedule.open-url`.
   - Um ou mais grupos de destinatários e um canal de entrega.
   - Estados: ativa ou pausada. Uma agenda de painel sem publicação não envia e registra o motivo no histórico.

2. **Destinatários por grupo, resolvidos pelo hospedeiro.** Duas interfaces novas no núcleo, implementadas pelo hospedeiro:
   - `RecipientDirectory`: lista os grupos do tenant (para o editor) e os membros de um grupo no momento do envio, como identificadores de usuário.
   - `UserScopeResolver`: monta o `Scope` de um usuário sem requisição, com as mesmas regras do `ScopeResolver`. Usuário inativo ou desconhecido não recebe, e o histórico registra o código.

   Sem as duas, a agenda fica indisponível no tenant, como o assistente sem `DesignAssistant`.

3. **Cada destinatário recebe o que o próprio escopo permite.**
   - O núcleo confere `PermissionEvaluator.can(escopo, VIEW, publicação)` e os destinos da publicação para cada destinatário, como o visualizador faz. Quem não poderia abrir o painel não recebe.
   - O painel é desenhado com o escopo do destinatário. Destinatários com escopo idêntico (mesmo tenant, papéis e atributos, sem considerar o identificador do usuário) compartilham um desenho; com isso, um envio a dois grupos de revendas diferentes gera dois desenhos, um por revenda.
   - Atributo de escopo que use o identificador do usuário (`:scope.userId`) faz o agrupamento considerar o usuário, e o desenho passa a ser por pessoa. [inferência: o núcleo sabe pela definição dos datasets da publicação se algum usa `:scope.userId`; conferir na tarefa do agrupamento]

4. **Desenho no servidor por interface.** O núcleo ganha `DashboardRenderer`, com `render(publicação, escopo, formato, largura)` devolvendo os bytes e o tipo.
   - A implementação padrão fica num módulo novo e opcional, `archboard-render`, só com JDK 17 e Jackson. Ela abre o Chromium sem tela pelo protocolo de depuração do Chrome (CDP), com o cliente WebSocket do JDK, carrega a página de desenho, espera o sinal de pronto e tira a captura (`Page.captureScreenshot`, imagem da página inteira) ou o PDF (`Page.printToPDF`).
   - O Chromium é um programa da instalação, como o banco: o hospedeiro o instala na imagem e informa o caminho em `render.chromium-path`. O ArchBoard não baixa navegador em tempo de execução nem o distribui. [inferência: por não ser dependência distribuída, o Chromium fica fora do ADR-017; registrar no `THIRD_PARTY.md` como requisito de instalação]
   - O hospedeiro pode trocar a implementação, por exemplo por um serviço de desenho próprio.

5. **Página de desenho servida pelo hospedeiro.** Como no telão, o ArchBoard não serve páginas no modo embarcado.
   - O pacote React ganha o componente `DashboardSnapshot`, que lê o tíquete do fragmento da URL, abre a publicação sem animações e marca o documento como pronto quando todos os widgets terminam de carregar, com o resultado ou o erro.
   - O hospedeiro serve uma rota pública com esse componente, e o endereço vai em `render.page-url`.
   - Widget com erro faz o desenho falhar com o código do erro: um painel incompleto não é enviado.

6. **Tíquete de desenho.** O renderizador recebe um tíquete opaco, aleatório (256 bits), guardado no `CacheStore` com o escopo do destinatário e a publicação.
   - Vale por `render.timeout` e é apagado ao fim do desenho.
   - É aceito, com `Authorization: Render <tíquete>`, só nas mesmas rotas do link de exibição (`/display/release`, `/display/settings`, `/display/data` e `/display/streams/{dataset}`), limitado à publicação dele e com o escopo dele. O resto da API o recusa.
   - Não é assinado, e por isso não pede segredo novo. Só circula entre o servidor e o Chromium da instalação, e não vai ao destinatário.

7. **Entrega pelo produto.** O núcleo ganha `DeliveryChannel`, implementado pelo hospedeiro, com uma chave (como `email` ou `whatsapp`) e um nome.
   - Recebe o tenant, a agenda, a ocorrência, os identificadores dos destinatários de um mesmo desenho, o arquivo (bytes, tipo e nome), o título do painel, o link e o idioma de cada destinatário. O texto padrão da mensagem vem dos resource bundles do ArchBoard, e o canal pode trocá-lo.
   - O ArchBoard não guarda endereço, número nem credencial de envio. O canal resolve o endereço pelo identificador do usuário.
   - Devolve sucesso ou falha com um código; exceção conta como falha.

8. **Execução e repetição.**
   - O starter verifica as agendas vencidas a cada `schedule.poll-interval`. Cada ocorrência é reservada no banco por uma atualização condicional (`next_run_at` vencido e reserva livre ou expirada), e só a instância que reservou a executa. Isso vale para várias instâncias do hospedeiro sem bloqueio distribuído.
   - Se a instalação ficou parada, só a ocorrência vencida mais recente é enviada; as anteriores ficam no histórico como puladas.
   - Uma falha de desenho ou de entrega volta à fila depois de `schedule.retry-interval`, até `schedule.max-attempts` tentativas por ocorrência e por desenho. Depois disso, a ocorrência fica como falha, sem nova tentativa até a próxima ocorrência.
   - O desenho tem limite de concorrência (`render.max-concurrent`) e de tempo (`render.timeout`).

9. **Histórico sem conteúdo.** Cada desenho de cada ocorrência gera uma linha em `dashboard_delivery`: tenant, agenda, ocorrência prevista, início e fim, publicação e versão, grupo, quantidade de destinatários, tentativa, resultado (`sent`, `partial`, `failed`, `skipped`) e o código do erro. Não guarda o arquivo, o escopo, endereços nem a lista de usuários. A retenção é `schedule.history-days`.

10. **API e permissão.**
    - Rotas `/schedules`: listar, criar, ler, alterar, pausar, retomar e excluir; `/schedules/{id}/deliveries` para o histórico; `/schedules/options` para os grupos, os canais e os formatos liberados.
    - Ação nova `SCHEDULE` sobre `DASHBOARD`. Na implementação padrão por papéis, `DASH_PUBLISHER` pode agendar, porque enviar é distribuir a publicação.
    - Criar, alterar, pausar e excluir vão para a auditoria. Cada envio também, sem conteúdo.

11. **Liga e desliga.** `schedule.available` (instalação) diz se a função existe; `schedule.enabled` (tenant) a liga para o tenant. As duas vêm desligadas. A tela de agenda só aparece com as duas ligadas e com as interfaces do hospedeiro presentes, informadas em `/settings/effective`.

12. **Modo serviço fica para depois.** O `archboard-server` não tem de onde tirar grupos nem canal. A agenda nele entra num pacote seguinte, com implementações configuráveis das duas interfaces.

13. **Parâmetros de lista e de sim/não no designer** (item 6 do pedido). Pacote à parte, `add-param-options`: o `ParamSpec` ganha opções declaradas pela fonte, e o designer usa lista de escolha e interruptor. Não depende da agenda.

## Consequências

- O ADR-006 passa a admitir PDF e envio agendado, só por esta função. A exportação manual continua só em imagem.
- Tabelas de tenant novas: `dashboard_schedule` e `dashboard_delivery` (RFC-001, seção 8).
- O hospedeiro que liga a agenda precisa instalar o Chromium, servir a rota com o `DashboardSnapshot` e implementar `RecipientDirectory`, `UserScopeResolver` e `DeliveryChannel`.
- Um envio a muitos escopos diferentes custa um desenho por escopo. `schedule.max-recipients` e `render.max-concurrent` limitam o custo.
- A suíte do `archboard-render` precisa do Chromium no CI. [inferência: o CI já instala o Chromium do Playwright para o teste visual; conferir se o mesmo binário serve]

## Alternativas consideradas

| Alternativa | Por que não |
| --- | --- |
| Desenhar os gráficos em Java | Reimplementaria os 35 tipos de widget, com resultado diferente do que a pessoa vê |
| ECharts no servidor com Node | Exige outro runtime no hospedeiro e desenha só os gráficos, não o painel inteiro |
| Playwright Java para controlar o Chromium | Traz um driver em Node por plataforma e baixa navegador; o CDP pelo cliente WebSocket do JDK basta para navegar, esperar e capturar |
| Reaproveitar o link de exibição do telão | O escopo dele é sintético e sem papéis, e o link é criado por quem publica; aqui o escopo tem de ser o de cada destinatário |
| Reaproveitar o token de incorporação | Só existe no modo serviço e exige `embed.signing-key` |
| Um desenho por destinatário sempre | Custo proporcional ao número de pessoas sem ganho de isolamento, já que escopos idênticos veem os mesmos dados |
| Canal de e-mail dentro do ArchBoard | Poria credencial de envio e endereço de pessoas no ArchBoard; o canal é do tenant e do produto |

## Adendo de 22/12/2026 — Idioma de quem recebe, imagens e código do erro de desenho

Três lacunas apareceram na implementação e no aceite do pacote `add-scheduled-delivery` (versão 0.10.0). Proposto no PR de especificação; o merge do PR vale como aceite.

### Contexto

1. O item 7 diz que o canal recebe "o idioma de cada destinatário", mas nenhuma interface do hospedeiro informa esse idioma. O envio sai com `Delivery.locales` vazio. [confirmado: `ScheduleRunner` monta o `Delivery` com o mapa vazio]
2. Sem idioma, a página de desenho usa o idioma do navegador do servidor. O Chromium sem tela costuma vir em `en-US`, e então números, datas e textos do painel saem em inglês para uma pessoa do Brasil. [inferência: depende da imagem da instalação; o `desenho.html` da aplicação web usa o idioma do navegador]
3. O item 6 aceita o tíquete `Render` só em `/display/release`, `/display/settings`, `/display/data` e `/display/streams/{dataset}`. O widget `image` busca o arquivo em `/display/assets/{id}`, e por isso não aparece no painel enviado. [confirmado: `DisplayController` aceita só `Display` nessa rota]
4. O link de exibição já limita `/display/assets/{id}` aos arquivos que os widgets `image` da própria publicação referenciam, no tenant dela. [confirmado: `AssetService.infoForDisplay`]
5. Quando um widget falha, a página de desenho informa o código (por exemplo, `widget.needs-config` ou `data.timeout`), mas o histórico guarda só `render.widget-failed`. O código mais preciso fica só no parâmetro da exceção e se perde. No aceite, foi preciso depurar à mão para descobrir que o ranking do exemplo pedia configuração. [confirmado: `ChromiumRenderer` e `ScheduleRunner`]
6. O catálogo já tem `locales` e `default-locale` na instalação (RFC-005). [confirmado]

### Decisão

1. **O hospedeiro informa o idioma de cada pessoa.** O `RecipientDirectory` ganha o método `Optional<String> locale(String tenantId, String userId)`, com implementação padrão que devolve vazio. Assim, os hospedeiros que já existem continuam compilando e funcionando como hoje.
   - O idioma vale quando está em `locales`. Primeiro tenta o código inteiro (`pt-BR`), depois só a língua (`pt` casa com o primeiro de `locales` que começa por `pt`). Sem idioma, ou com um idioma fora da lista, vale `default-locale`.
   - O idioma escolhido entra na chave do agrupamento dos desenhos (item 3), junto com o escopo. Duas pessoas com o mesmo escopo e idiomas diferentes recebem desenhos diferentes, porque números, datas e textos do painel mudam com o idioma.
   - O `Delivery` passa a levar o idioma de cada destinatário em `locales`, e o canal escolhe o texto da mensagem por ele.
2. **O desenho sai no idioma escolhido.** A `RenderRequest` ganha o campo `locale`.
   - O `ChromiumRenderer` acrescenta `&locale=<idioma>` ao fragmento da página e fixa o idioma do navegador pelo protocolo do Chrome (`Emulation.setLocaleOverride`), para que o `Intl` da página siga o mesmo idioma.
   - O `DashboardSnapshot` usa o idioma do fragmento, quando ele estiver entre os idiomas do pacote, no lugar do idioma do `ArchBoardProvider`.
   - O idioma não é segredo e não amplia o acesso: o tíquete continua sendo a única credencial.
3. **Imagens no painel enviado.** O tíquete `Render` passa a valer também em `/display/assets/{id}`, com a mesma regra do link de exibição: só os arquivos que os widgets `image` da publicação do tíquete referenciam, no tenant do tíquete. O resto da API continua recusando o tíquete. Esta decisão muda a lista de rotas do item 6.
4. **O histórico guarda o código do widget.** A linha do histórico (item 9) ganha o campo `detail_code`, com o código que a página de desenho informou. O `errorCode` continua com o código estável do desenho (`render.widget-failed`), para quem já o consome.
   - O campo só aceita um código no formato dos códigos do ArchBoard (letras minúsculas, dígitos, hífen e pontos, como `widget.needs-config`), com até 100 caracteres. Qualquer outra coisa fica vazia. O histórico continua sem conteúdo, escopo e endereços.
   - A rota `/schedules/{id}/deliveries` devolve `detailCode`, e a tabela de histórico da gaveta mostra esse código ao lado do código do erro.
   - O mesmo vale para o código do erro de dados que a página informa (`data.*`).

### Consequências

- As interfaces mudam só por acréscimo: o método novo do `RecipientDirectory` tem implementação padrão, e a `RenderRequest` ganha um campo. Um `DashboardRenderer` próprio do hospedeiro pode ignorar o idioma. [inferência: a `RenderRequest` é um record; o construtor antigo continua como sobrecarga]
- Nova migração JPA para `detail_code` em `dashboard_delivery`.
- Um envio a pessoas com o mesmo escopo e idiomas diferentes custa um desenho por idioma. `render.max-concurrent` continua limitando o custo.
- Nenhum parâmetro novo no catálogo: valem `locales` e `default-locale`.
- O trabalho entra num change package novo, proposto depois do aceite deste adendo, com o aceite estendido: a mesma agenda envia em `pt-BR` e em `es` a pessoas de idiomas diferentes; um painel com imagem sai com a imagem; um widget sem configuração deixa `widget.needs-config` no histórico.

### Alternativas consideradas

| Alternativa | Por que não |
| --- | --- |
| Idioma no `UserScopeResolver` ou num atributo do escopo | O escopo decide o que a pessoa vê, e o idioma não muda isso. Pôr o idioma no escopo mudaria a chave do cache de dados sem necessidade |
| Interface nova só para o idioma | Mais uma peça para o hospedeiro implementar. O `RecipientDirectory` já é quem conhece as pessoas |
| Um desenho só, no idioma padrão do tenant, para todos | A pessoa que lê em espanhol recebe números e datas no formato de outro idioma, e a mensagem do canal fica num idioma e o painel em outro |
| Idioma só no texto da mensagem, sem mudar o desenho | O painel continuaria no idioma do navegador do servidor |
| Imagem embutida no documento enviado ao Chromium | Muda o caminho do widget `image` só para o desenho, e o painel enviado deixaria de ser o mesmo que a pessoa vê |
| Trocar `render.widget-failed` pelo código da página em `errorCode` | Quebra quem trata os códigos estáveis do desenho. Um campo à parte mantém os dois |
