# ADR-014 — Renderizador Flutter nativo na v1

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

Os apps dos produtos são em Flutter. A alternativa de abrir o visualizador web numa WebView foi descartada para a v1: a decisão é exibir os painéis com widgets nativos.

## Decisão

1. O pacote `archboard_flutter` implementa o **visualizador**. O editor continua só na web.
2. O pacote lê o mesmo JSON do painel e consome a mesma API. Nenhum formato próprio.
3. Cobertura da v1, por categoria de widget:

| Categoria | No Flutter v1 |
| --- | --- |
| Indicadores | Todos |
| Gráficos | Linha, área, colunas, barras, empilhados, agrupados, pizza, rosca, radar, dispersão, combinado; funil por desenho próprio |
| Tabelas | Tabela de dados e ranking; a tabela dinâmica fica para depois |
| Conteúdo | Texto rico, imagem, data e hora, texto rolante; `iframe` não é suportado |
| Controles | Todos |
| Estrutura | Abas, contêiner, grupo, carrossel |
| Telão | Moldura, título e fundo |
| Mapa | Coroplético por desenho próprio a partir do GeoJSON registrado |

4. Tipo de widget sem implementação nativa aparece como aviso no lugar, e o restante do painel é exibido. O comportamento é configurável: aviso (padrão), ocultar, ou abrir o painel inteiro em WebView.
5. Layout: no modo grade, o app usa o breakpoint pelo tamanho da tela; no modo canvas, escala a tela fixa.
6. Interações: variáveis, filtros globais, filtro cruzado e blueprint. O interpretador de expressões em Dart segue a gramática e a suíte de conformidade do ADR-008.
7. Tempo real pelo mesmo canal do ADR-011.
8. Widgets de terceiros: o hospedeiro registra implementações Dart pelo mesmo `type` usado na web.
9. Offline: o app guarda a última publicação e os últimos dados recebidos, e indica a hora da atualização. Edição offline não existe.

## Bibliotecas

| Função | Candidata | Situação |
| --- | --- | --- |
| Gráficos | `fl_chart` | Licença MIT [inferência, conferir o arquivo LICENSE antes de adotar] |
| Estado | A do próprio pacote, sem impor gerenciador ao app | — |
| SSE e WebSocket | Clientes do ecossistema Dart | Conferir licença |

A regra de licenças do ADR-010 vale para o Flutter.

## Consequências

- O escopo da v1 cresce em um pacote de mudança (`add-flutter-renderer`) e em um terceiro interpretador de expressões.
- Todo widget novo do catálogo passa a ter duas implementações, ou declara que não tem versão nativa.
- A paridade visual entre web e Flutter é verificada por testes de imagem com os mesmos dados falsos do protótipo.
- O contrato de widget ganha um campo que informa as plataformas suportadas, usado pelo editor para avisar o autor.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| WebView do visualizador web | Recusada pelo decisor para a v1; fica como opção de configuração para tipos não suportados |
