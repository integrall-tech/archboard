## Próxima versão

- Tabela de dados: campo `date` ou `datetime` sai como data, ou data e hora, no idioma e no fuso do aparelho, como no web.
- Ranking: `asReceived` mostra as linhas como vieram, sem somar nem ordenar, com a posição do papel `position`.
- Widget novo `goal-bar`: barra de zero até a meta, com uma marca no valor esperado.

## 0.2.0

Conclui o add-flutter-renderer (Fase B): mapa coroplético, testes de imagem, comparação com o web, aparelhos e uso
sem conexão, e as correções de formato e de gráficos que a comparação encontrou.

- Teste sem conexão e na volta dela com o painel da fase 1 (`test/offline`), e a garantia de que o token do app e os
  dados de tempo real não vão para a guarda. O visualizador lê a hora pelo `clock` (dia corrente, período e hora dos
  dados guardados).
- Testes em tela pequena, celular deitado, tablet e TV (`test/aparelhos`): sem estouro, sem widget fora da tela ou
  sobreposto, breakpoint pela largura, telão com a proporção, fonte do sistema ampliada e rotação do aparelho.
- Comparação web × Flutter das telas `viewer` e `display` (`test/comparacao`): os mesmos painéis e dados mostram os
  mesmos valores nos dois lados.
- Percentual e número compacto como no web: até uma casa decimal, sem zero à direita (`71%`, `R$ 0`, `184,3 mil`).
- Gráfico de linha e de área: o eixo de valores parte do zero, como no web.
- Barras deitadas (`bar`): nome inteiro da categoria à esquerda, valores embaixo e espessura pela altura.
- Teste de imagem de cada widget nativo nos dois temas (`test/visual`), com os dados do protótipo e referências do Linux
  (`tool/visual_docker.sh`). Os widgets de data e relógio passam a ler a hora pelo `clock`, que o teste fixa.
- Capturas de tela no README e no pub.dev (campo `screenshots`), geradas por `example/test_capturas` com os painéis de
  demonstração do exemplo; o exemplo ganha um menu com os painéis comercial, telão e mapa por UF.
- Gráficos: o eixo de valores usa um intervalo redondo para umas cinco divisões, como o ECharts do web, e reserva a
  largura do maior rótulo, numa linha só. Antes, num gráfico alto, o eixo marcava a cada ~30 px e os rótulos quebravam.
- Mapa coroplético (`choropleth-br`) por desenho próprio: por UF, com o recorte do IBGE embutido no pacote (cópia
  idêntica da do pacote React, ADR-021 e adendo), ou por município, com o GeoJSON informado pelo app no novo parâmetro
  `geojson` (chave `br-municipios`). Escala de cor da paleta, legenda, crédito "Fonte: IBGE" visível e `select` pelo
  toque na região.

## 0.1.0

Primeira versão publicada: a Fase A do add-flutter-renderer, o que o painel comercial pede no app, e o que a
Fase B já entregou (canvas, tempo real, blueprint, conteúdo, controles, estrutura e telão). O mapa coroplético, o
campo de plataformas no editor web e os testes visuais ficam para a 0.2.0.

- Telão: `panel-title` (título que cresce com a área, subtítulo e relógio), `frame` (borda, espessura e
  arredondamento) e `backdrop` (cor ou gradiente linear, com opacidade), sem dados e sem a moldura de cartão.
- Conteúdo, controles e estrutura: `rich-text` (markdown restrito, só link `https`, aberto pelo app em `aoAbrirLink`),
  `date-time`, `marquee` (com pausa), `image` (arquivo do repositório do tenant, só em memória); `select`, `date-range`,
  `search` (grava 300 ms depois da última tecla), `button` e `switch` ligados às variáveis; `container`, `group` (sem
  moldura), `tabs` e `carousel`, com os filhos numa grade interna ou em pixels relativos ao pai no canvas. Os filhos
  pedem dados como os widgets de topo, e o popup de grupo do blueprint passa a mostrar o grupo nativo.
- Canvas livre: a tela fixa do painel escalada com o ajuste (`contain`, `cover`, `stretch`), widgets em pixels com
  rotação e camada, fundo em cor ou gradiente linear, e tela cheia sem as barras do sistema (o voltar do aparelho sai).
- Tempo real: cliente SSE próprio sobre o `http` (cabeçalhos do app, `Last-Event-ID`, novo token depois de 401) e um
  canal por dataset `stream`, com `replace` e `append` (janela e `reset`), reconexão com espera crescente, espera longa
  depois de recusa e canais fechados em segundo plano. O contador mostra o sinal ao vivo; o nó `stream` do blueprint
  recebe as mensagens.
- Blueprint: o motor do web portado para Dart, com os nove tipos de nó, o limite de passos e os parâmetros do tenant.
  O evento do widget entra no grafo depois do filtro cruzado; visibilidade mantém o espaço na grade; popups abrem
  dentro do visualizador; temporizadores param em segundo plano.
- Navegação: `aoNavegar` recebe `NavegarParaRota` (rota declarada no tenant, com os parâmetros calculados) ou
  `NavegarParaPainel` (slot e variáveis); quem navega é o app.
- Interpretador Dart da linguagem de expressões do blueprint, porte do TypeScript, com a suíte de conformidade de
  `schema/expressoes/conformidade.json` rodando no CI ao lado do TypeScript e do Java.

- App de exemplo (`example/`), com um painel de demonstração respondido dentro do app ou o painel de um servidor.
- Pacote criado (add-flutter-renderer, Fase A): tipos do painel gerados do esquema, cliente da API com renovação de
  token, erros em `problem+json` e idiomas a partir das mensagens do pacote React.
- `ArchBoardViewer`, por publicação ou slot e sem estado global: grade com o breakpoint pela largura disponível,
  registro de widgets aberto ao app, estados de carregamento, vazio e erro por widget, uma chamada de dados por
  dataset e parâmetros, atualização automática pausada em segundo plano, tema claro, escuro ou herdado do app e as
  paletas do web.
- Variáveis do painel e do app, com os períodos calculados no aparelho.
- Barra de filtros: um controle por item de `filters`, conforme o tipo da variável (período com os presets e os
  últimos 12 meses, lista com escolha múltipla, opções, sim/não, número, data e texto). Só os widgets ligados à
  variável recarregam.
- Filtro cruzado: o toque num gráfico, no ranking ou numa célula da tabela emite `select`, que grava a variável
  ligada pelas `interactions`; o mesmo valor de novo limpa.
- Indicadores: cartão de KPI, contador (anima até o valor novo, parado com as animações desligadas no aparelho),
  medidor e anel de progresso sobre a meta ou o máximo.
- Os doze gráficos da v1 com o `fl_chart` (MIT), o funil por desenho próprio, a legenda automática e o resumo para
  leitor de tela do web.
- Tabela de dados, com ordenação pelo cabeçalho e paginação, e ranking com barra proporcional.
- Widget sem versão nativa segue `mobile.unsupported-widget`.
- Sem conexão, o último resultado fica na tela com a hora da atualização.
- Cache no aparelho (`mobile.offline-cache`): a última publicação e os últimos dados, numa `GuardaLocal` que o app
  passa, uma por usuário (`GuardaEmArquivos`, sobre `dart:io`, ou `GuardaEmMemoria`). O painel já visto abre sem
  conexão; quando ela volta, recarrega e a indicação de dados antigos some.
