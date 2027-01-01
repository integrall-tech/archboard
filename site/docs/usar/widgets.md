---
title: Widgets
---

# Widgets

Cada widget tem um tipo, propriedades e, quando mostra dados, um contrato: os papéis que espera do dataset (por exemplo, `valor` e `categoria`) e os campos que o autor liga a cada papel.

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

O produto pode registrar widgets próprios ao lado dos do catálogo.

## Quando o servidor já calculou

- **`goal-bar`:** ligue `value` ao realizado, `target` à meta e, se houver, `expected` ao esperado até hoje. A marca do esperado fica na mesma escala da barra.
- **`ranking`:** por padrão, soma as linhas de mesmo nome e ordena do maior para o menor. Se a ordem e as posições já vêm prontas, ou se o valor é um percentual, ligue "Manter a ordem recebida, sem somar" e, se houver, o papel `position`.

## Regras de segurança dos widgets de conteúdo

- **`rich-text`:** Markdown restrito (títulos, ênfase, listas, links `https:`). HTML aparece como texto; nenhum script.
- **`image`:** só arquivos do repositório do tenant (PNG, JPEG, WebP), escolhidos ou enviados no editor. URL externa não é aceita, e SVG é recusado.
- **`iframe`:** só endereços `https` cuja origem esteja em `widgets.iframe-allowed-origins` do tenant, conferidos ao salvar, ao publicar e de novo no visualizador. O conteúdo abre isolado (`sandbox`), sem acesso à página.

Todos os widgets aparecem nos temas claro e escuro:

![Visualizador no tema escuro](/img/telas/visualizador-escuro.png)
