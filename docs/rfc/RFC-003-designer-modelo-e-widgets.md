# RFC-003 — Designer, modelo do painel e contrato de widget

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 004, 010, 012

## 1. Resumo

O painel é um documento JSON versionado. O designer edita esse documento em dois modos de layout. Todo widget entra pelo mesmo contrato de três partes.

## 2. Modelo do painel

```json
{
  "schemaVersion": 1,
  "id": "uuid",
  "name": "Vendas do mês",
  "layout": {
    "mode": "grid",
    "columns": 24, "rowHeight": 16, "gap": 8,
    "breakpoints": { "lg": 1200, "md": 996, "sm": 768, "xs": 480 }
  },
  "theme": { "scheme": "light", "palette": "default", "background": null },
  "refresh": { "intervalSeconds": 300 },
  "variables": [ { "key": "periodo", "type": "dateRange", "default": "thisMonth" } ],
  "filters": [ { "id": "f1", "variable": "periodo", "targets": ["w1", "w2"] } ],
  "widgets": [
    {
      "id": "w1", "type": "kpi-card", "typeVersion": 1, "name": "Faturamento",
      "placement": { "lg": { "x": 0, "y": 0, "w": 6, "h": 6 } },
      "data": { "dataset": "vendas.total", "params": { "periodo": "{{periodo}}" },
                "mapping": { "value": "total", "compare": "totalAnterior" } },
      "props": { "title": "Faturamento", "format": "currency" },
      "style": {},
      "locked": false, "hidden": false
    }
  ],
  "blueprint": { "nodes": [], "edges": [] }
}
```

Campos opcionais do widget aprovados em 30/11/2026 (pacote `add-grid-designer`), aditivos ao `schemaVersion` 1:

- `parent`: `{ "id", "slot" }`, widget pai de estrutura (ADR-022).
- `interactions`: lista de `{ "event", "variable" }`, filtro cruzado sem blueprint (RFC-004, seção 1.2).
- `style`: chaves da seção 4.1.

No modo `canvas`, `layout` vira `{ "mode": "canvas", "width": 1920, "height": 1080, "fit": "contain" }` e o `placement` de cada widget vira `{ "x": 120, "y": 80, "w": 480, "h": 270, "rotation": 0, "z": 3 }`.

## 3. Contrato de widget

```ts
export interface WidgetDefinition<P = unknown> {
  type: string;                     // "kpi-card"
  typeVersion: number;
  name: I18nText;
  category: "indicator" | "chart" | "table" | "content" | "control" | "structure" | "screen" | "map";
  icon: string;
  defaultSize: { grid: { w: number; h: number }; canvas: { w: number; h: number } };
  minSize: { grid: { w: number; h: number }; canvas: { w: number; h: number } };
  defaultProps: P;
  dataContract?: DataContract;      // papéis de campo que o widget espera
  acceptsStream?: boolean;
  platforms: ("web" | "flutter")[];  // onde o widget tem implementação (ADR-014)
  actions: ActionSpec[];            // o que o blueprint pode mandar o widget fazer
  events: EventSpec[];              // o que o widget emite
  configSchema: ConfigSchema;       // abas e campos do painel direito
  aiDescription: I18nText;          // quando usar, para o assistente
  migrate?: (props: unknown, from: number) => P;
  render: React.ComponentType<WidgetRenderProps<P>>;
}

export interface WidgetRenderProps<P> {
  props: P;
  style: WidgetStyle;
  data: WidgetData;                 // { status, fields, rows, error, updatedAt, live? }
  size: { width: number; height: number };
  theme: ResolvedTheme;
  mode: "edit" | "view";
  emit: (event: string, payload?: unknown) => void;
}

export interface DataContract {
  roles: { key: string; label: I18nText; type: "dimension" | "measure" | "time"; required: boolean; multiple?: boolean }[];
}
```

Regras:

- O widget não busca dados. Ele recebe `data` já resolvido e trata os estados `loading`, `empty`, `error` e `ready`.
- Dataset de tempo real (ADR-011): só widget com `acceptsStream` recebe os dados; os outros mostram erro `widget.stream-unsupported`. `data.live` traz o estado do canal (`connected`, `reconnecting`) e se a última entrega foi amostrada; o invólucro do widget mostra o indicador, e o widget não precisa tratar.
- O widget não lê variáveis globais direto; elas chegam por `props` ou por ação.
- `configSchema` é declarativo. O editor monta o formulário. Campo customizado é permitido por um ponto de extensão, mas é exceção.
- O widget não conhece o modo de layout.

## 4. Catálogo da v1

| Categoria | Tipos |
| --- | --- |
| Indicadores | `kpi-card`, `counter`, `gauge`, `ring-progress`, `goal-bar` |
| Gráficos | `line`, `area`, `column`, `bar`, `stacked`, `grouped`, `pie`, `donut`, `radar`, `scatter`, `funnel`, `combo` |
| Tabelas | `data-table`, `ranking`, `pivot` |
| Conteúdo | `rich-text`, `image`, `date-time`, `marquee`, `iframe` |
| Controles | `select`, `date-range`, `search`, `button`, `switch` |
| Estrutura | `tabs`, `container`, `group`, `carousel` |
| Telão | `frame`, `panel-title`, `backdrop` |
| Mapa | `choropleth-br` |

O `iframe` só aceita origens da lista permitida do tenant.

- **`image`:** só arquivos do `/assets` do tenant, por id. URL externa não é aceita.
- **`iframe`:** a origem é conferida contra `widgets.iframe-allowed-origins` no núcleo, ao salvar e ao publicar, e de novo no visualizador. O elemento sempre leva `sandbox`, e nunca `allow-scripts` junto com `allow-same-origin`, para o conteúdo não escapar do isolamento.
- **Repositório de arquivos (`AssetStore`, `/assets`):** por tenant, com suíte de contrato. A implementação desta versão grava no banco do ArchBoard (`assets.store = database`, padrão), ou usa a loja do hospedeiro (`custom`). `disk` e `s3` ficam para quando houver pedido (o S3 traria o SDK da AWS) e, até lá, impedem a subida. API: `POST /assets?name=` com o arquivo no corpo, `GET /assets`, `GET /assets/{id}` (com `nosniff` e CSP isolado), `GET /assets/{id}/info` e `DELETE /assets/{id}`. Quem edita painéis envia e apaga; quem vê publicações lê. Tipos aceitos: PNG, JPEG, WebP, WOFF2, WOFF e TTF, conferidos pelo conteúdo; SVG não é aceito, porque pode carregar script. Tamanho máximo: `assets.max-size`.

### 4.1 Propriedades e dados dos widgets (detalhado em 30/11/2026, pacote `add-viewer-and-widgets`)

**Convenções comuns**

- **Papéis e ligação.** Cada widget declara papéis de campo no `dataContract`. `data.mapping` liga o papel a um campo do dataset (`{ "value": "total" }`). Papel sem ligação usa o campo de mesmo nome. Papel obrigatório sem campo correspondente nos dados mostra o aviso "configure os dados" no lugar do conteúdo, sem erro. Papel com `multiple` aceita vários campos separados por vírgula (`"total,meta"`). O invólucro resolve a ligação e entrega ao widget, em `data.mapping`, a lista de campos de cada papel.
- **Números.** `format`: `number` (padrão), `integer`, `currency`, `percent` ou `compact`; `decimals` fixa as casas. A moeda vem do `unit` do campo (ex.: `BRL`), ou da prop `currency`. `percent` recebe pontos percentuais (71 é "71%"). A formatação usa o idioma do provider (`Intl.NumberFormat`). `compact` com moeda mostra "R$ 184 mil".
- **Agregação nos indicadores.** Com mais de uma linha, o indicador soma cada medida (`aggregate: "sum"`, padrão) ou usa a primeira linha (`"first"`).
- **Textos.** Toda prop de texto é `I18nText`.
- **Título.** `title`, opcional, aparece no topo do widget.
- **Eventos.** Gráficos, ranking e tabelas emitem `select` com `{ "field", "value" }` ao clicar num item. Ações de widget ficam para o pacote `add-blueprint`.
- **Acessibilidade.** Gráficos têm `role="img"` e `aria-label` com o título e um resumo dos dados (quantidade de itens, maior e menor valor).
- **Conteúdo.** O conteúdo de cada widget fica num elemento com `data-testid` igual ao `id` do widget; o painel da fase 1 usa como `id` os identificadores de conteúdo do contrato de telas (`kpi-faturamento`, `chart-por-dia`…).

**Indicadores**

| Tipo | Papéis | Props além de `title`, `format`, `decimals`, `aggregate` |
| --- | --- | --- |
| `kpi-card` | `value` (medida, obrigatório), `compare` (medida) | `compareLabel`; `positiveIsGood` (padrão `true`). Variação em % sobre `compare`; com `format: "percent"`, diferença em p.p. Mostra ▲ ou ▼ |
| `counter` | `value` (medida, obrigatório) | `durationMs` (padrão 600): anima do valor anterior ao novo; sem animação com `prefers-reduced-motion`. `acceptsStream: true` |
| `gauge` | `value` (obrigatório), `target` | `max` (usado sem `target`), `targetLabel`. Mostra o percentual de `value` sobre `target` ou `max` |
| `ring-progress` | `value` (obrigatório), `target` | Iguais ao `gauge` |
| `goal-bar` | `value` (obrigatório), `target` (obrigatório), `expected` | Barra de zero até `target`, com uma marca em `expected`. Mostra o percentual da meta e, com `expected`, o percentual esperado |

**Gráficos** (ECharts, ADR-020)

| Tipo | Papéis | Props além de `title`, `format`, `decimals` |
| --- | --- | --- |
| `line`, `area` | `category` (dimensão ou tempo, obrigatório), `value` (medida, obrigatório, vários), `series` (dimensão) | `smooth`, `labels`, `legend` |
| `column`, `bar` | Iguais, mais `target` (medida) em `bar`, desenhado como marca de meta | `labels`, `legend`; `bar` é horizontal |
| `stacked`, `grouped` | Iguais ao `column` | `stacked` empilha as séries; `grouped` as coloca lado a lado; `percent` (só `stacked`) normaliza em 100% |
| `pie`, `donut` | `category` (obrigatório), `value` (obrigatório) | `labels` (padrão percentual), `legend` |
| `radar` | `category` (obrigatório), `value` (vários) | `legend` |
| `scatter` | `x` e `y` (medidas, obrigatórios), `series` (dimensão) | `legend` |
| `funnel` | `category` (obrigatório), `value` (obrigatório) | `labels` |
| `combo` | `category` (obrigatório), `value` (colunas, vários), `line` (linhas, vários) | `secondaryAxis` (linhas no eixo da direita), `legend` |

`legend` vale `auto` (padrão: aparece com mais de uma série), `true` ou `false`.

**Tabelas**

| Tipo | Papéis | Props além de `title` |
| --- | --- | --- |
| `data-table` | — (todas as colunas dos dados) | `columns` (lista de `{ field, label, format, decimals }`, opcional), `pageSize` (padrão 10), `sortable` (padrão `true`), `striped`. Campo de tipo `date` ou `datetime` sai como data, ou data e hora, no idioma do provider e no fuso de quem vê |
| `ranking` | `category` (obrigatório), `value` (obrigatório), `position` (medida) | `limit` (padrão 10), `format`, `decimals`, `bars` (padrão `true`), `asReceived` (padrão `false`). Soma por categoria e ordena do maior para o menor; com `asReceived`, mostra as linhas como vieram, com a posição de `position` ou, sem ele, a ordem da linha |
| `pivot` | `rows` (dimensão, obrigatório, vários), `columns` (dimensão), `value` (medida, obrigatório) | `format`, `decimals`, `totals` (padrão `true`). Soma os valores de cada célula |

**Conteúdo**

| Tipo | Props |
| --- | --- |
| `rich-text` | `content`: Markdown restrito (títulos, negrito, itálico, listas, parágrafos e links `https:`), desenhado como elementos React. HTML aparece como texto; outros esquemas de link não viram link. Nenhum JavaScript de autor |
| `date-time` | `display`: `date`, `time` ou `datetime` (padrão); `seconds` (padrão `false`). Fuso e idioma do navegador e do provider |
| `marquee` | `text`; `speed` em px/s (padrão 60). Parado, com o texto inteiro visível por quebra de linha, com `prefers-reduced-motion` |
| `image` | `asset`: id de um arquivo do repositório do tenant (PNG, JPEG ou WebP), escolhido no editor por lista ou envio; `alt`: texto alternativo (sem ele, a imagem é decorativa); `fit`: `contain` (padrão), `cover` ou `fill`. O arquivo vem pelo cliente da API, com o token, e é mostrado por URL `blob:` local, liberada ao sair; URL externa nunca é usada. No telão por link, vem de `GET /display/assets/{id}`, que só serve arquivos referenciados por um `image` da publicação do link. Se a página do hospedeiro tiver CSP, o `img-src` precisa aceitar `blob:` |
| `iframe` | `url`: endereço `https` cuja origem está em `widgets.iframe-allowed-origins` (comparação exata de esquema, host e porta; sem usuário e senha na URL); `label`: descrição para leitores de tela (atributo `title`); `allowScripts`: liga `allow-scripts` no `sandbox` (padrão desligado). O `sandbox` vai sempre, e `allow-same-origin` nunca. O núcleo recusa ao salvar e ao publicar a `url` fora da regra (violação `widget.iframe.origin` em `$.widgets[n].props.url`); url ausente deixa o widget vazio. O visualizador lê a lista pelos parâmetros do visualizador e confere de novo: painel antigo com origem retirada mostra o widget bloqueado. No editor, o iframe não recebe cliques, para o widget poder ser selecionado e arrastado |

**Telão** (detalhado em 01/12/2026, pacote `add-free-canvas`). Sem dados; disponíveis nos dois modos, numa categoria própria da biblioteca (ADR-004).

| Tipo | Props |
| --- | --- |
| `panel-title` | `title`, `subtitle` opcional, `align` (`left`, padrão, `center`, `right`), `clock` (padrão `false`: relógio no canto, como o `date-time` com `display: "time"`) |
| `frame` | Moldura decorativa sem filhos: `title` opcional, `borderColor`, `borderWidth` (padrão 2), `radius` (padrão 12). Fundo transparente: o que estiver atrás aparece |
| `backdrop` | Fundo: `fill`, uma cor ou um gradiente linear `{ "type": "linear", "angle": 135, "stops": ["#0b1d2a", "#081318"] }`; `opacity` de 0 a 1 (padrão 1). Fundo com imagem fica para o pacote do repositório de arquivos |

`image` e `iframe` passam ao pacote `add-templates-packages-server`, que cria o repositório de arquivos (`/assets`) e a lista de origens conferida no núcleo. `tabs`, `container`, `group` e `carousel` passam ao pacote `add-grid-designer`, com o ADR do campo de widget pai no esquema.

**Controles** (detalhado em 30/11/2026, pacote `add-grid-designer`). O controle não lê nem grava variável direto: declara `variable`, recebe o valor atual em `value` (o visualizador preenche) e emite `change` com o novo valor; o visualizador grava a variável como escolha do usuário. As opções vêm das `options` da variável.

| Tipo | Props | Comportamento |
| --- | --- | --- |
| `select` | `variable`, `label`, `multiple` | Seleção única ou múltipla (variável `list`) |
| `date-range` | `variable`, `label` | Presets e últimos 12 meses, como a barra de filtros |
| `search` | `variable`, `label`, `placeholder` | Grava 300 ms depois da última tecla |
| `button` | `label`, `variable`, `value` | Com `variable`, grava `value`; sem, só emite `click` para o blueprint |
| `switch` | `variable`, `label` | Grava `true` ou `false` |

**Estrutura** (ADR-022). Os filhos ficam na grade interna do pai.

| Tipo | Props |
| --- | --- |
| `container` | `title` |
| `group` | — (sem moldura) |
| `tabs` | `tabs`: lista de `{ key, label }`; `defaultTab` |
| `carousel` | `pages`: lista de `{ key, label }`; `intervalSeconds` (padrão 8); pausa ao passar o mouse ou focar, botão de pausa (WCAG 2.2.2) e troca manual com `prefers-reduced-motion` |

**Estilo por widget.** `style` aceita `background`, `borderColor`, `borderWidth`, `radius`, `padding`, `textColor` e `showTitle`. Cada chave só sobrescreve o que o painel define; chave ausente segue o tema.

**Mapa**

| Tipo | Papéis | Props |
| --- | --- | --- |
| `choropleth-br` | `region` (dimensão: sigla da UF ou código IBGE do município, obrigatório), `value` (medida, obrigatório) | `level`: `uf` (padrão) ou `municipio`; `format`, `decimals`, `legend` |

O recorte de UF vem embutido no pacote, da malha simplificada do IBGE, com o crédito "Fonte: IBGE" visível no widget (ADR-021). O de municípios chega pela propriedade `geojson` do provider, na chave `br-municipios`, até existir o registro de GeoJSON no servidor (ADR-015). As regiões são casadas pela propriedade `codarea` de cada feição, como na API de malhas do IBGE; a sigla da UF é convertida no código.

## 5. Designer

Áreas da tela:

| Área | Conteúdo |
| --- | --- |
| Cabeçalho | Nome do painel, desfazer e refazer, modo de layout, tema, filtros globais, blueprint, pré-visualizar, salvar, publicar |
| Painel esquerdo | Abas: componentes, camadas, datasets, templates, variáveis, recursos |
| Canvas | Grade ou canvas livre, com réguas e zoom no modo livre |
| Painel direito | Abas do widget selecionado (dados, estilo, interação) ou do painel, quando nada está selecionado |
| Rodapé | Zoom, dimensão, breakpoint em edição, contagem de widgets, estado de salvamento |
| Assistente | Gaveta lateral com a conversa da IA |

Operações comuns aos dois modos: arrastar da biblioteca, selecionar, seleção múltipla, copiar e colar, duplicar, excluir, bloquear, ocultar, renomear, desfazer e refazer com no mínimo 100 passos, atalhos de teclado, salvamento automático do rascunho.

Só na grade: compactação vertical, edição por breakpoint, redefinir um breakpoint a partir de outro.

Só no canvas livre: réguas, guias, encaixe em bordas e centros, alinhar e distribuir, agrupar e desagrupar, ordem de empilhamento, rotação, zoom e panorâmica.

### 5.2 Canvas livre (detalhado em 01/12/2026, pacote `add-free-canvas`)

- **Mesmo editor.** O `DashboardEditor` escolhe o motor pelo `layout.mode`: no canvas, a tela é `designer-canvas` (contrato de telas), com cabeçalho, painel direito, dados, filtros, versões e publicação compartilhados com a grade.
- **Tela.** Largura e altura da tela vêm de `layout.canvas.presets` (RFC-005) ou são digitadas; zoom de 10% a 400%, com "ajustar à janela"; panorâmica com espaço + arrastar ou o botão do meio; réguas em pixels da tela.
- **Teclas.** Alt (Option) desliga o encaixe enquanto pressionada; Shift mantém a proporção ao redimensionar e gira em passos de 15°; setas movem 1 px e Shift + setas, 10 px; Delete exclui; Ctrl/Cmd + G agrupa e Ctrl/Cmd + Shift + G desagrupa; `]` e `[` sobem e descem uma camada, Ctrl/Cmd + `]` e `[` levam ao topo e ao fundo.
- **Encaixe.** Distância de `layout.canvas.snap` (padrão 8 px), em bordas e centros dos outros widgets e da tela e em espaçamentos iguais. Widget girado encaixa pelo retângulo que o envolve.
- **Grupos** pelo widget `group`, com posição dos filhos relativa ao grupo (ADR-022, item 7). Duplo clique entra no grupo para editar um filho; Esc sai.
- **Conversão** entre modos, por ação explícita e em um passo de desfazer: grade → canvas a partir do `lg` (colunas, altura de linha e espaçamento escalados para a largura da tela); canvas → grade com `x` e `w` em colunas de 24 e `y` e `h` em linhas, só no `lg`; os outros breakpoints saem compactados do `lg`.

### 5.1 Ícones da barra (detalhado em 01/12/2026, pacote `add-custom-icons`)

Os botões de ação do cabeçalho do editor mostram só o ícone, com dica (tooltip) e rótulo acessível com o nome da ação; a dica aparece também no foco do teclado. Os ícones padrão são os da marca (`docs/marca/icones`).

O hospedeiro troca qualquer ícone pela propriedade `icons` do `ArchBoardProvider`, por nome: uma URL de imagem (texto) ou um elemento React (por exemplo, um ícone da biblioteca do hospedeiro). O que não for informado fica com o padrão. Nomes: `resetBreakpoint`, `filters`, `shortcuts`, `assistant`, `blueprint`, `preview`, `exportImage`, `history`, `publish`, `saveTemplate`. O nome da ação continua vindo dos pacotes de idioma, e não do ícone.

Na biblioteca (pacote `add-library-icons`), cada tipo de widget aparece em ladrilho com o ícone em cima e o nome embaixo, e as abas do painel esquerdo têm ícone em cima do rótulo (`componentsTab`, `layersTab`, `datasetsTab`, `variablesTab`). O ícone de um tipo vem, nesta ordem: da propriedade `icons` com a chave `widget:<tipo>`; do campo `icon` da definição do widget, quando é imagem (URL ou data URI); do pacote; e, sem nenhum, das iniciais do tipo.

## 6. Tema

- Esquema claro ou escuro por painel, ou `inherit` para seguir o hospedeiro.
- Paleta categórica escolhida de um conjunto, com possibilidade de paleta do tenant.

### 6.1 Paletas (detalhado em 30/11/2026, pacote `add-viewer-and-widgets`)

- **Embutidas.** O pacote traz quatro paletas categóricas: `default` (10 cores), `cool` (8), `warm` (8) e `mono` (6, tons de uma cor). Cada paleta tem uma lista de cores para o esquema claro e outra para o escuro. As cores são do ArchBoard.
- **Contraste.** Toda cor tem contraste de pelo menos 3:1 com o fundo padrão do Mantine no seu esquema (branco no claro, `dark-7` no escuro), o mínimo da WCAG 2.1 para elementos gráficos (critério 1.4.11).
- **Paletas do tenant.** O parâmetro `theme.palettes` (RFC-005) lista os identificadores oferecidos no editor. As cores das paletas do tenant chegam ao visualizador pela propriedade `palettes` do `ArchBoardProvider`, informada pelo hospedeiro; paleta do tenant com o mesmo identificador de uma embutida a substitui. A entrega das cores pelo servidor fica para o pacote que implementar a API `/settings`.
- **Paleta desconhecida.** Identificador que não é embutido nem informado pelo hospedeiro usa a `default`, sem erro.
- **Esquema.** `light` e `dark` fixam o esquema; `inherit` (ou ausente) segue o hospedeiro. Trocar o esquema troca o tema dos widgets sem nova chamada de dados.
- O tema do ECharts e os tokens das tabelas são derivados dos tokens Mantine do hospedeiro (ADR-020).
- Estilo por widget só sobrescreve o que o painel define.
- **Fundo do painel** (detalhado em 01/12/2026, pacote `add-free-canvas`). `theme.background` é uma cor ou o mesmo gradiente linear do `backdrop`. Na grade, vale como fundo da página do painel; no canvas, como fundo da tela fixa.
- **Paleta de telão.** Paleta embutida `display`, de alto contraste sobre fundo escuro (pelo menos 3:1 com o fundo `#081318`). Painel novo em canvas começa com esquema escuro e a paleta `display`.

## 7. Estado do editor

Um store por instância de editor, criado no `DashboardEditor` e descartado ao desmontar. Toda alteração é um comando com `apply` e `revert`. O assistente de IA produz os mesmos comandos, agrupados num patch.

### 7.1 Envio agendado (detalhado em 22/12/2026, pacote `add-scheduled-delivery`)

Dois componentes atendem o envio agendado do ADR-031 [confirmado: `web/archboard-react/src/telas/AgendasDoPainel.tsx` e `src/visualizador/DashboardSnapshot.tsx`]:

- `DashboardSchedules`: a gaveta das agendas de um painel (`schedules-drawer`), aberta por "Agendar envio" (`open-schedules`) na lista de painéis. Aparece só em painel publicado e com `schedule.enabled` efetivo no tenant. Tem a tabela das agendas (`schedules-table`), o formulário de criação e alteração (`schedule-form`) e o histórico da agenda escolhida (`schedule-history`), com o código de cada falha. Os grupos, os canais, os formatos e o fuso vêm de `GET /schedules/options`. O formulário manda só o dia da frequência escolhida.
- `DashboardSnapshot`: a página de desenho, sem estado de editor. Lê o tíquete do fragmento, chama as rotas `/display/*` com `Authorization: Render` e marca o elemento raiz com `data-archboard-snapshot` (`ready` ou `error`) e `data-archboard-snapshot-error` com o código. Painel com widget em erro, de tipo desconhecido ou sem configuração não fica pronto [confirmado: `DashboardSnapshot.test.tsx`]. O renderizador do servidor espera essa marca (`archboard-render`).

## 8. Contrato de tela

O protótipo HTML em `prototype/index.html` é o contrato de tela do designer e do visualizador. Cada tela tem `data-screen`, cada região tem `data-testid`, e os dados falsos estão em `prototype/fixtures.json`. A implementação usa os mesmos identificadores e os mesmos dados falsos nos testes E2E. Ver `docs/prototipo/contrato-de-telas.md`.
