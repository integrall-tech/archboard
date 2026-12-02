# canvas-layout Specification

## Purpose
Canvas livre: painéis de tela fixa com widgets em pixels, rotação e camadas; visualização escalada, tela cheia e quiosque; editor com encaixe, guias, grupos e conversão de modo; widgets de telão; e links de exibição com escopo fixo para telões sem usuário logado (ADR-022, ADR-024, RFC-003). Criada pelo pacote `add-free-canvas`.

## Requirements

### Requirement: Modo de layout em canvas livre

O sistema SHALL suportar painéis com `layout.mode = canvas`, de largura e altura fixas, com widgets posicionados em pixels, com rotação e ordem de empilhamento.

#### Scenario: Exibição em tela diferente

- **WHEN** um painel de 1920×1080 é exibido numa tela de 3840×2160 com ajuste `contain`
- **THEN** o painel aparece inteiro, ampliado duas vezes, sem distorção

### Requirement: Mesmo catálogo nos dois modos

O sistema SHALL permitir qualquer widget registrado nos dois modos de layout, sem que o widget conheça o modo.

#### Scenario: Gráfico no canvas

- **WHEN** o autor solta um `donut` num painel em canvas livre
- **THEN** o widget é criado com o tamanho padrão de canvas da definição e renderiza como na grade

### Requirement: Guias e encaixe

O editor SHALL mostrar guias e encaixar o widget arrastado em bordas e centros de outros widgets e da tela.

#### Scenario: Alinhamento ao arrastar

- **WHEN** a borda esquerda do widget arrastado chega a 4 pixels da borda esquerda de outro
- **THEN** o widget encaixa na mesma coordenada e uma guia vertical aparece

#### Scenario: Encaixe desligado

- **WHEN** o autor arrasta com a tecla modificadora de precisão pressionada
- **THEN** o widget se move sem encaixe

### Requirement: Grupos e camadas

O editor SHALL permitir agrupar widgets num `group`, com a posição dos filhos relativa ao grupo (ADR-022, item 7), mover, girar e redimensionar o grupo como unidade, bloquear e ocultar camadas e alterar a ordem de empilhamento.

#### Scenario: Agrupar e desagrupar

- **WHEN** o autor agrupa três widgets e depois desagrupa
- **THEN** os três voltam à mesma posição absoluta na tela, e cada ação é um único passo de desfazer

#### Scenario: Camada bloqueada

- **WHEN** uma camada está bloqueada
- **THEN** clicar sobre ela no canvas não a seleciona, e ela continua selecionável pela lista de camadas

### Requirement: Conversão explícita entre modos

O editor SHALL converter um painel de grade para canvas, e o inverso, apenas por ação explícita do autor, gerando novo `placement` e mantendo dados, propriedades e estilo.

#### Scenario: Grade para canvas

- **WHEN** o autor converte um painel em grade para canvas de 1920×1080
- **THEN** cada widget recebe posição e tamanho em pixels equivalentes ao layout `lg`
- **AND** a conversão é um único passo de desfazer

### Requirement: Link de exibição com escopo fixo

O sistema SHALL gerar links de exibição com token que carrega um escopo definido na publicação, com validade e revogação, sem permitir edição.

#### Scenario: Token revogado

- **WHEN** um administrador revoga um link de exibição
- **THEN** a próxima chamada de dados feita por esse link é recusada e a tela mostra aviso de acesso encerrado

#### Scenario: Token fora do servidor de logs

- **WHEN** o telão abre o link de exibição
- **THEN** o token chega ao servidor só no cabeçalho `Authorization: Display`, nunca na URL da requisição

#### Scenario: Link vencido

- **WHEN** a validade de um link termina
- **THEN** as chamadas com ele são recusadas com `display.link.expired` e a tela mostra aviso de acesso encerrado

### Requirement: Exibição em tela cheia

O visualizador SHALL escalar a tela fixa do canvas com o ajuste do painel (`contain`, `cover` ou `stretch`), oferecer tela cheia e esconder o cursor parado na exibição.

#### Scenario: Cursor parado no telão

- **WHEN** o `DashboardDisplay` está em exibição e o cursor fica parado por 3 segundos
- **THEN** o cursor some e volta ao mover o mouse

### Requirement: Teclado e precisão no canvas

O editor SHALL mover o widget selecionado com as setas em passos de 1 pixel e, com Shift, de 10 pixels, manter a proporção ao redimensionar com Shift e girar em passos de 15° com Shift.

#### Scenario: Passo de 10 pixels

- **WHEN** o autor seleciona um widget em `x = 100` e pressiona Shift + seta para a direita
- **THEN** o widget passa a `x = 110`, num único passo de desfazer

### Requirement: Criação de painel em canvas

A lista de painéis SHALL criar painéis em canvas quando o modo estiver liberado no tenant, com o tamanho de tela escolhido entre `layout.canvas.presets`, esquema escuro e a paleta `display`.

#### Scenario: Telão 4K

- **WHEN** o autor cria um painel em canvas com a predefinição 3840x2160
- **THEN** o rascunho nasce com `layout` `{ "mode": "canvas", "width": 3840, "height": 2160, "fit": "contain" }`

### Requirement: Widgets de telão

O catálogo SHALL incluir `panel-title`, `frame` e `backdrop`, sem dados, nos dois modos de layout (RFC-003, seção 4.1).

#### Scenario: Fundo em gradiente

- **WHEN** o autor coloca um `backdrop` com gradiente linear de duas cores a 135°
- **THEN** o widget desenha o gradiente e fica atrás dos widgets de camada maior

### Requirement: Desempenho com muitos widgets

O editor de canvas SHALL manter o arrasto fluido com 150 widgets na tela.

#### Scenario: Arrasto com 150 widgets

- **WHEN** o autor arrasta um widget num painel com 150 widgets, no Chromium do CI
- **THEN** o percentil 95 do tempo de quadro fica abaixo de 33 ms

### Requirement: Gestão dos links de exibição

O editor SHALL criar, listar e revogar os links de exibição de uma publicação para quem pode publicar, mostrando o token uma única vez, na criação (ADR-024).

#### Scenario: Token mostrado uma vez

- **WHEN** um publicador cria um link de exibição com escopo `vendedorId = 42` e validade de 30 dias
- **THEN** o link completo aparece só nessa resposta, e a lista mostra nome, escopo, validade e estado, sem o token
