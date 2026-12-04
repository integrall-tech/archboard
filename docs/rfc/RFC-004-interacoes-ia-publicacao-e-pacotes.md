# RFC-004 — Interações, IA, publicação e pacotes

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 006, 008, 009, 012

## 1. Interações

Três níveis, do mais simples ao mais livre.

### 1.1 Variáveis globais

```json
{ "key": "filial", "type": "string", "default": null, "source": "url|host|control", "label": "Filial" }
```

Tipos: `string`, `number`, `boolean`, `date`, `dateRange`, `list`. Entram nos parâmetros dos datasets e em textos com `{{chave}}`. O hospedeiro pode passar valores pela propriedade `variables` do visualizador.

Detalhamento aprovado em 29/11/2026 (spec `viewer` do pacote `add-viewer-and-widgets`):

- **Período.** `dateRange` aceita `{ "inicio", "fim" }` (datas ISO), um mês `"AAAA-MM"` ou um preset: `today`, `yesterday`, `last7Days`, `last30Days`, `thisMonth`, `lastMonth` ou `thisYear`. O visualizador converte para o objeto antes da chamada, no fuso do navegador. `date` aceita `"AAAA-MM-DD"`, `today` e `yesterday`.
- **Precedência.** Da maior para a menor: escolha do usuário num controle, propriedade `variables` do hospedeiro, URL e padrão do painel.
- **URL.** Só para `source: "url"`, pelo parâmetro `v.<chave>`; lista pelo parâmetro repetido.
- **Opções.** Uma variável pode declarar `options`, lista de `{ "value", "label" }`, para controles de seleção.

### 1.2 Filtros globais

Um controle grava numa variável e lista os widgets alvo. Filtro cruzado: um widget de gráfico declara o evento `select`; a configuração do widget liga esse evento a uma variável, sem abrir o blueprint.

Detalhamento aprovado em 30/11/2026 (pacote `add-grid-designer`): a ligação fica no widget, em `interactions: [{ "event": "select", "variable": "filial" }]`. No visualizador, o `select` grava `value` na variável, como escolha do usuário (maior precedência); selecionar de novo o mesmo valor limpa a escolha. Os controles (`select`, `date-range`, `search`, `button`, `switch`) gravam pela mesma via: declaram `variable` nas props e emitem `change` (RFC-003, seção 4.1).

No visualizador, cada item de `filters` vira um controle na barra de filtros, conforme o tipo e as `options` da variável. O campo `targets` é informativo, usado pelo editor ("afeta 8 widgets"); o que cada widget recebe vem dos parâmetros dele. Opções vindas de dataset ficam para outro pacote: o servidor hoje só aceita `/data` para um widget que usa o dataset, e isso exige mudança na RFC-002 e no núcleo.

### 1.3 Blueprint

Grafo de nós e ligações salvo em `blueprint`.

```json
{
  "nodes": [
    { "id": "n1", "kind": "widget", "ref": "w4", "x": 80, "y": 60 },
    { "id": "n2", "kind": "condition", "expr": "valor.total > 100000", "x": 320, "y": 60 },
    { "id": "n3", "kind": "visibility", "targets": ["w9"], "x": 560, "y": 40 }
  ],
  "edges": [
    { "from": "n1:click", "to": "n2:in" },
    { "from": "n2:true", "to": "n3:show" }
  ]
}
```

| Nó | Portas de entrada | Portas de saída |
| --- | --- | --- |
| `widget` | Uma por ação do widget | Uma por evento do widget |
| `condition` | `in` | `true`, `false` |
| `transform` | `in` | `out` |
| `variable` | `set` | `changed` |
| `timer` | `start`, `stop` | `tick` |
| `visibility` | `show`, `hide`, `toggle` | — |
| `popup` | `open`, `close` | `closed` |
| `navigate` | `go` | — |
| `stream` | — | `message` |

Regras de execução:

- O grafo roda no visualizador, no navegador.
- Ciclos são permitidos só se passarem por um `timer`. O validador recusa os demais.
- Cada disparo tem limite de 200 passos; ao estourar, o fluxo para e o erro vai ao console do painel.
- Expressões seguem o ADR-008.
- `navigate` só aceita rotas declaradas pelo hospedeiro ou outros painéis publicados.

Detalhamento aprovado em 02/12/2026 (pacote `add-blueprint`):

- **Linguagem.** Referência em `docs/referencia/linguagem-de-expressoes.md` (ADR-008, adendo). A expressão enxerga `valor`, o dado que chegou pela porta, e `variaveis.<chave>`.
- **`widget`.** As portas de saída são os `events` da definição do widget. As de entrada são as `actions` da definição mais `recarregar`, que todo widget com dataset recebe do invólucro, sem declarar.
- **`condition`** (`expr`) segue por `true` só com resultado `verdadeiro`. **`transform`** (`expr`) emite o resultado em `out`. **`variable`** (`key`, `expr` opcional) grava a variável com `valor` ou com o resultado da expressão e emite `changed`. **`timer`** (`intervalSeconds`, no mínimo `data.min-refresh`) emite `tick` enquanto ligado.
- **`visibility`** (`targets`). Widget oculto não reorganiza a grade: o espaço fica vazio, para a tela não mudar de lugar. No canvas, o widget some.
- **`popup`.** Abre por cima do painel, com `close` e `closed`:
  - `group`: um widget `group` do mesmo painel marcado com `popupOnly: true`, que não aparece no layout;
  - `dashboard`: outro painel publicado (por `slot` do hospedeiro), no mesmo visualizador, com `variables` montadas por expressões a partir de `valor`.
- **`navigate`.** O visualizador não navega sozinho: emite o evento `onNavigate` para o hospedeiro, com `{ kind: "route", route, params }` ou `{ kind: "dashboard", slot }`. `route` precisa estar em `blueprint.navigate-routes`; os parâmetros vêm de expressões. Endereço com esquema (`https:`, `javascript:`…) é recusado no editor e no núcleo.
- **`stream`** (`ref`) aponta para um widget do painel que usa um dataset de tempo real e emite `message` a cada entrega, com a linha em `valor`. O canal é o mesmo do widget (ADR-011): o servidor só abre canal para widget do painel.
- **Validação.** Ao salvar, no núcleo: tipos de nó conhecidos, portas existentes, expressões válidas pelo interpretador Java, ciclo só através de `timer`, destino de `navigate`. Ao publicar, também nós órfãos (widget removido). Códigos: `blueprint.node.duplicate`, `blueprint.node.config`, `blueprint.node.orphan`, `blueprint.edge.format`, `blueprint.edge.node-not-found`, `blueprint.edge.port`, `blueprint.cycle`, `blueprint.expression.invalid` (com `reason` e `position`), `blueprint.variable.not-found`, `blueprint.navigate.route`, `blueprint.slot.not-allowed`, `blueprint.popup.not-popup-group`, `blueprint.timer.minimum`.
- **Portas de nó `widget`.** Vêm da definição do widget, que fica no pacote React e pode ser do hospedeiro: o núcleo confere só o formato do nome da porta; o editor confere se o evento ou a ação existe e não deixa publicar com porta desconhecida.
- **Console.** Na pré-visualização do editor, cada passo (nó, porta, valor) e o ponto em que um limite parou o disparo.
- **Execução** (tarefas 4.1 e 4.2). Um disparo é um evento de widget, um `tick`, uma mensagem de `stream` ou o `closed` de um popup. O motor percorre o grafo em largura a partir das saídas disparadas; cada entrega de valor a uma porta de entrada é um passo, e o disparo para ao passar de `blueprint.max-steps`. Erro de expressão para só aquele ramo e vai ao console. `condition` repassa o valor que recebeu pela saída escolhida. `timer` sem nada ligado a `start` começa com o painel; com `start` ligado, espera o sinal. O evento do widget entra no grafo depois do filtro cruzado das `interactions`. Parâmetros de `/settings/viewer` (no telão, `/display/settings`); sem resposta, os padrões do catálogo. [confirmado: `web/archboard-react/src/blueprint/motor.ts`]
- **Efeitos no visualizador** (tarefas 4.3 a 4.6). `visibility` deixa a célula no lugar, invisível (`visibility: hidden`), e os vizinhos não se movem. `popup` abre um diálogo por nó (abrir de novo o mesmo nó troca o conteúdo); o grupo `popupOnly` fica fora do layout; o painel por slot abre num visualizador dentro do diálogo, com as variáveis calculadas. Fechar o popup, pelo usuário ou pela entrada `close`, emite `closed` como disparo novo. `navigate` chama `onNavigate` do `DashboardViewer` (sem a propriedade, nada acontece). `stream` recebe as entregas do mesmo canal do widget: em `append`, uma mensagem por linha nova; em `replace`, só a última linha, para um retrato inteiro não virar um disparo por linha. Na pré-visualização do editor, o console de depuração mostra passos, erros de expressão e o nó em que o disparo passou do limite, com as 200 linhas mais recentes. [confirmado: `web/archboard-react/src/visualizador/DashboardViewer.tsx`, `web/archboard-react/src/editor/blueprint/ConsoleDeDepuracao.tsx`]

## 2. Assistente de IA

### 2.1 Fluxo

1. O usuário escreve o pedido na gaveta do assistente.
2. O agente consulta os catálogos e o contexto do painel.
3. O agente envia um patch. O núcleo valida.
4. O designer mostra o patch numa camada de rascunho, com os widgets novos ou alterados destacados.
5. O usuário aceita, pede ajuste ou descarta. Aceitar aplica os comandos e cria um passo único de desfazer.

### 2.2 Formato do patch

```json
{
  "summary": "Adiciona ranking de vendedores e filtro por filial",
  "ops": [
    { "op": "addWidget", "widget": { "type": "ranking", "placement": { "lg": { "x": 12, "y": 0, "w": 12, "h": 12 } },
        "data": { "dataset": "vendas.por-vendedor", "mapping": { "label": "vendedor", "value": "total" } },
        "props": { "title": "Ranking de vendedores", "limit": 10 } } },
    { "op": "addVariable", "variable": { "key": "filial", "type": "string" } },
    { "op": "updateWidget", "id": "w1", "set": { "data.params.filial": "{{filial}}" } }
  ]
}
```

Operações: `addWidget`, `updateWidget`, `moveWidget`, `removeWidget`, `addVariable`, `addFilter`, `setTheme`, `setLayout`. `setBlueprint` fica fora desta versão: o grafo de interações é do autor (ADR-009, adendo de 03/12/2026).

- Widget novo usa id provisório (`novo-1`…); ao aceitar, o designer troca pelos ids definitivos, e as referências no mesmo patch acompanham.
- `updateWidget.set` aceita só caminhos sob `props.`, `data.`, `style.` e `placement.`.
- Validação no núcleo, antes de o designer mostrar o rascunho: esquema do painel, tipo de widget do catálogo da sessão e de `widgets.enabled-types`, dataset visível ao usuário, sobreposição no layout em grade e caminho permitido. Códigos: `assistant.patch.schema`, `assistant.patch.widget-type`, `assistant.patch.dataset`, `assistant.patch.overlap`, `assistant.patch.path-not-allowed`, `assistant.patch.widget-not-found`. O erro volta ao agente como resultado de `proposePatch`. [confirmado: `java/archboard-core/src/main/java/tech/integrall/archboard/core/assistente/PatchApplier.java` e `PatchValidator.java`]

### 2.3 Sessão

- `POST /assistant/sessions` cria a conversa para um painel. O corpo traz o catálogo de tipos de widget do frontend (tipo, versão, categoria, contrato de dados e `aiDescription` no idioma do usuário), tratado como dado não confiável; catálogo fora da forma responde 422 com `assistant.catalog.invalid` e as violações.
- `GET /assistant/sessions?dashboardId=` devolve a conversa mais recente do usuário no painel, com falas e rascunhos, para a gaveta reabrir com o histórico; sem conversa, 204. A sessão é de quem a criou: a de outro usuário responde 404.
- `POST /assistant/sessions/{id}/messages` envia a mensagem (texto e, opcionalmente, a seleção atual) e responde em SSE:

| Evento | Conteúdo |
| --- | --- |
| `text` | `{ delta }`: trecho da resposta |
| `tool` | `{ name, status }`: ferramenta em uso, sem argumentos nem resultado |
| `draft` | `{ draftId, summary, patch }`: patch já validado pelo núcleo |
| `question` | `{ text }`: o agente pede um dado ao autor |
| `done` | `{ tokens, toolCalls }`: fim da mensagem |
| `error` | `{ code }`: por exemplo `assistant.budget.exceeded` |

- `POST /assistant/sessions/{id}/drafts/{draftId}/decision` registra `accepted` ou `discarded`. "Ajustar" é uma mensagem nova, com o rascunho atual no contexto.
- Fechar a conexão SSE cancela a mensagem: o servidor interrompe a chamada ao modelo. [confirmado: `java/archboard-rest/src/main/java/tech/integrall/archboard/rest/AssistantController.java`]
- Quem pode editar o painel pode usar o assistente. Desligado (`assistant.enabled`) ou indisponível (`assistant.available`), a API responde 403 com `assistant.disabled` ou `assistant.unavailable`.

### 2.4 Limites

- Sem ferramenta de aplicar, publicar, criar dataset ou ler linhas de dados.
- Orçamento de tokens e de chamadas de ferramenta por mensagem, configurável por tenant.
- Toda sessão é registrada em auditoria com o patch proposto e a decisão do usuário: eventos `assistant.draft.proposed` (resumo e hash do prompt) e `assistant.draft.decided`. Sessões e mensagens ficam em tabelas próprias (migração `V6`).
- Passar do orçamento encerra a mensagem com `error {code: "assistant.budget.exceeded"}`; um rascunho válido já proposto continua de pé.
- Linhas de dados só vão ao modelo com `assistant.send-data-samples` ligado: até `assistant.max-sample-rows` por dataset, com o escopo do usuário.
- Implementação padrão no módulo `archboard-assistant`, com provedor atrás de `ModelProvider`; o primeiro é o OpenRouter, com `anthropic/claude-haiku-5.5` como padrão (ADR-026).
- A chave do provedor vem, nesta ordem: do bean `DesignAssistant` do hospedeiro (que traz a própria), da conexão `llm` do tenant (`assistant.connection`) ou de `assistant.api-key` da instalação. Sem nenhuma, o assistente fica indisponível para o tenant (ADR-026, adendo).

## 3. Publicação

| Estado | Tabela | Quem vê |
| --- | --- | --- |
| Rascunho | `dashboard` | Autores |
| Versão | `dashboard_version` | Autores, para histórico e restauração |
| Publicação | `dashboard_release` | Destinatários definidos em `release_target` |

- Publicar copia o JSON e a lista de datasets usados. Edições posteriores não afetam o que está no ar.
- O destino combina papéis, usuários e um `slot` do hospedeiro (por exemplo `home.vendedor`).
- O hospedeiro pergunta "qual publicação está no slot X para este usuário" e monta o visualizador.
- Reverter reativa uma publicação anterior e registra quem fez.
- Telão: `POST /dashboards/{id}/releases/{rid}/display-links` gera um link com token de escopo fixo, validade e revogação; a exibição usa `GET /display/release`, `POST /display/data` e, para o tempo real, `GET /display/streams/{dataset}`, com o cabeçalho `Authorization: Display <token>` (ADR-024 e adendo).

Validação antes de publicar: todos os datasets existem e são publicáveis, todos os tipos de widget estão registrados, o blueprint passa no validador, nenhum `iframe` aponta para origem não permitida.

## 4. Templates

Um template é um painel sem tenant. Datasets aparecem por chave. Ao aplicar, o editor lista as chaves que existem no tenant e as que faltam, e deixa os widgets sem dataset em estado "sem dados", sem falhar.

Níveis: templates do produto (entregues pelo hospedeiro por arquivo ou bean) e templates do tenant.

- **Produto:** arquivos `archboard/templates/*.json` no classpath, ou um bean `TemplateProvider` do hospedeiro; só aparecem com `templates.product-enabled`. Formato do arquivo: `{"format": "archboard-template", "formatVersion": 1, "id": "gestor-comercial", "name": "...", "category": "...", "dashboard": {...}}`; o id vira `product:<id>`, e a miniatura opcional é o `.png` de mesmo nome ao lado. Arquivo fora do formato, painel inválido ou id repetido impedem a subida (`template.file.invalid`). Template do produto não se apaga (`template.read-only`).
- **Tenant:** tabela própria `dashboard_template` (migração `V9`; a `V8` é a do repositório de arquivos), sem dados nem segredo; o painel é gravado sem `id`, com nome, categoria e miniatura.
- **Miniatura:** gerada no navegador pela exportação PNG que o editor já tem, ao salvar o template, e guardada com ele.
- **Aplicar:** cria um painel novo a partir do template. Widget com dataset ausente mantém a referência e fica sem dados; o relatório nomeia as chaves presentes e as ausentes. A publicação continua recusando dataset inexistente.
- **Permissões:** quem pode editar painéis aplica template e salva painel como template; só `DASH_ADMIN` apaga template do tenant.
- **Formato:** o template guarda o `schemaVersion` do painel e passa pela mesma migração na leitura (ADR-012).
- **API:** `GET /templates` (galeria: fonte, nome, categoria, modo, número de widgets, datasets e os ausentes no tenant, se tem miniatura); `GET /templates/{id}` (com o documento migrado); `GET /templates/{id}/thumbnail`; `POST /templates/{id}/apply` com `{"name"}` opcional (201, painel novo e `presentDatasets`/`missingDatasets`); `POST /templates` com `{"dashboardId", "name", "category", "thumbnail"}` (miniatura em base64, PNG, JPEG ou WebP, até `assets.max-size`; o painel é o rascunho gravado); `DELETE /templates/{id}`. Auditoria: `template.saved`, `template.applied` e `template.deleted`.

## 5. Pacotes

Formato no ADR-012. Exportação: `POST /packages/export` com `{"dashboardIds": [...]}` devolve o ZIP (`application/zip`, para baixar), com `manifest.json`, `dashboards/<id>.json` (rascunho na versão atual), `datasets/<chave>.json` (só os do tenant que os painéis usam) e `assets/<id>.<ext>` (os arquivos que os widgets `image` referenciam). Auditoria `package.exported`.

Fluxo de importação:

1. `POST /packages/analyze` recebe o ZIP no corpo e devolve o relatório: painéis (`new` ou `conflict`, com o nome do existente), datasets do pacote (`create`, `exists` ou `not-allowed`, com a conexão e se ela falta no tenant), datasets usados que não existem nem vêm no pacote (`missingDatasets`), arquivos (`new`, `same` ou `renamed`) e quantos painéis serão migrados. Nada é gravado.
2. O usuário escolhe, por painel, entre criar cópia, substituir ou ignorar.
3. `POST /packages/import`, com o ZIP no corpo de novo e as escolhas na consulta (`?choice=<id>:copy`, `replace` ou `skip`; painel em conflito sem escolha responde `package.choice.invalid`), grava tudo numa transação, pelo `PackageImportStore` (ADR-028), e devolve criados, substituídos, cópias (id do pacote para o id novo), ignorados, datasets criados, arquivos criados e renomeados. Auditoria `package.imported`. Detalhes: painéis novos com o id do pacote, conflitos resolvidos por cópia, substituição ou ignorar, arquivos reaproveitados pelo conteúdo ou com id novo e referências reescritas.

Limites: tamanho máximo do ZIP, proteção contra caminhos fora da raiz e contra descompressão excessiva, tipos de arquivo de recurso restritos a imagens e fontes. Detalhes no adendo de 04/12/2026 ao ADR-012: conteúdo exportado, importação sem estado no servidor (o ZIP volta no `import`), datasets criados só se ausentes, limites da leitura, tipos aceitos sem SVG e permissão de `DASH_ADMIN`.
