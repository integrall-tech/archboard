## ADDED Requirements

### Requirement: Filtro cruzado no visualizador

O visualizador SHALL gravar na variável indicada em `interactions` o `value` de cada evento `select` do widget, como escolha do usuário, e limpar a escolha quando o mesmo valor for selecionado de novo.

#### Scenario: Clique numa fatia

- **WHEN** a rosca tem `interactions` com `select` e `familia`, e o usuário clica em "Bebidas"
- **THEN** a variável `familia` vale "Bebidas", e só as chamadas cujos parâmetros usam `{{familia}}` são refeitas

#### Scenario: Segundo clique

- **WHEN** o usuário clica de novo em "Bebidas"
- **THEN** a escolha é limpa e a variável volta ao valor de menor precedência

### Requirement: Controles gravam variáveis

O visualizador SHALL entregar a cada controle o valor atual da variável em `value` e gravar a variável quando o controle emitir `change`.

#### Scenario: Seleção de filial

- **WHEN** um `select` ligado à variável `filial` emite `change` com "mga"
- **THEN** a variável `filial` vale "mga" e a barra de filtros mostra o mesmo valor

### Requirement: Widgets de estrutura

O visualizador SHALL desenhar os filhos de cada widget de estrutura na grade interna do pai, com o breakpoint escolhido pela largura do pai (ADR-022).

#### Scenario: Abas

- **WHEN** um `tabs` tem dois filhos na aba "Vendas" e um na aba "Metas"
- **THEN** só os da aba ativa aparecem, e trocar de aba não refaz chamadas de dados já feitas

### Requirement: Estilo por widget

O visualizador SHALL aplicar as chaves de `style` do widget (`background`, `borderColor`, `borderWidth`, `radius`, `padding`, `textColor`, `showTitle`) sobre o tema do painel, mantendo o tema nas chaves ausentes.

#### Scenario: Fundo próprio

- **WHEN** um widget tem `style.background` e o painel está no tema escuro
- **THEN** o cartão usa o fundo do widget, e a borda e o texto seguem o tema
