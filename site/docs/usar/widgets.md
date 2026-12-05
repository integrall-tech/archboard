---
title: Widgets
---

# Widgets

Cada widget tem um tipo, propriedades e, quando mostra dados, um contrato: os papéis que espera do dataset (por exemplo, `valor` e `categoria`) e os campos que o autor liga a cada papel.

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

O produto pode registrar widgets próprios ao lado dos do catálogo.

## Regras de segurança dos widgets de conteúdo

- **`rich-text`:** Markdown restrito (títulos, ênfase, listas, links `https:`). HTML aparece como texto; nenhum script.
- **`image`:** só arquivos do repositório do tenant (PNG, JPEG, WebP), escolhidos ou enviados no editor. URL externa não é aceita, e SVG é recusado.
- **`iframe`:** só endereços `https` cuja origem esteja em `widgets.iframe-allowed-origins` do tenant, conferidos ao salvar, ao publicar e de novo no visualizador. O conteúdo abre isolado (`sandbox`), sem acesso à página.

Todos os widgets aparecem nos temas claro e escuro:

![Visualizador no tema escuro](/img/telas/visualizador-escuro.png)
