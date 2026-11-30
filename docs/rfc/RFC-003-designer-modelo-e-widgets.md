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
  data: WidgetData;                 // { status, fields, rows, error, updatedAt }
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
- O widget não lê variáveis globais direto; elas chegam por `props` ou por ação.
- `configSchema` é declarativo. O editor monta o formulário. Campo customizado é permitido por um ponto de extensão, mas é exceção.
- O widget não conhece o modo de layout.

## 4. Catálogo da v1

| Categoria | Tipos |
| --- | --- |
| Indicadores | `kpi-card`, `counter`, `gauge`, `ring-progress` |
| Gráficos | `line`, `area`, `column`, `bar`, `stacked`, `grouped`, `pie`, `donut`, `radar`, `scatter`, `funnel`, `combo` |
| Tabelas | `data-table`, `ranking`, `pivot` |
| Conteúdo | `rich-text`, `image`, `date-time`, `marquee`, `iframe` |
| Controles | `select`, `date-range`, `search`, `button`, `switch` |
| Estrutura | `tabs`, `container`, `group`, `carousel` |
| Telão | `frame`, `panel-title`, `backdrop` |
| Mapa | `choropleth-br` |

O `iframe` só aceita origens da lista permitida do tenant.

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

## 7. Estado do editor

Um store por instância de editor, criado no `DashboardEditor` e descartado ao desmontar. Toda alteração é um comando com `apply` e `revert`. O assistente de IA produz os mesmos comandos, agrupados num patch.

## 8. Contrato de tela

O protótipo HTML em `prototype/index.html` é o contrato de tela do designer e do visualizador. Cada tela tem `data-screen`, cada região tem `data-testid`, e os dados falsos estão em `prototype/fixtures.json`. A implementação usa os mesmos identificadores e os mesmos dados falsos nos testes E2E. Ver `docs/prototipo/contrato-de-telas.md`.
