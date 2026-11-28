## ADDED Requirements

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

O editor SHALL permitir agrupar widgets, mover o grupo como unidade, bloquear e ocultar camadas e alterar a ordem de empilhamento.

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
