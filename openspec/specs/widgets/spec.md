# widgets Specification

## Purpose
Comportamento comum dos widgets do catálogo da v1: ligação dos campos, formato de números, comparação e agregação nos indicadores, evento de seleção, acessibilidade dos gráficos, texto rico sem código de autor e identificação do conteúdo (RFC-003, seção 4.1; ADR-020 e ADR-021). Criada pelo pacote `add-viewer-and-widgets`.

## Requirements

### Requirement: Ligação dos campos

Cada widget do catálogo SHALL ler os dados pelos papéis do seu `dataContract`, usando o campo indicado em `data.mapping` ou, sem ligação, o campo de mesmo nome do papel. Papel obrigatório sem campo correspondente nos dados MUST mostrar um aviso de configuração no lugar do conteúdo, sem erro.

#### Scenario: Campo ligado

- **WHEN** um `kpi-card` tem `mapping` `{ "value": "total" }` e os dados trazem `total` igual a 1284300
- **THEN** o cartão mostra o valor de `total`

#### Scenario: Campo ausente

- **WHEN** um `kpi-card` não tem ligação para `value` e os dados não trazem campo `value`
- **THEN** o widget mostra o aviso de configuração e os demais widgets são exibidos

### Requirement: Formato de números

Os widgets SHALL formatar números pela prop `format` (`number`, `integer`, `currency`, `percent`, `compact`) e por `decimals`, no idioma do provider, com a moeda do `unit` do campo. `percent` MUST tratar o valor como pontos percentuais.

#### Scenario: Moeda em português

- **WHEN** o valor 1284300 do campo com `unit` `BRL` usa `format` `currency` e `decimals` 0, com o provider em pt-BR
- **THEN** o texto exibido é "R$ 1.284.300"

#### Scenario: Percentual

- **WHEN** o valor 71 usa `format` `percent`
- **THEN** o texto exibido é "71%"

### Requirement: Comparação no cartão de KPI

O `kpi-card` com o papel `compare` SHALL mostrar a variação com ▲ ou ▼: em percentual sobre o valor de comparação, ou em pontos percentuais quando `format` for `percent`, seguida de `compareLabel`.

#### Scenario: Faturamento

- **WHEN** o valor é 1284300 e a comparação é 1184779, com `compareLabel` "vs. outubro"
- **THEN** o cartão mostra "▲ 8,4% vs. outubro"

#### Scenario: Positivação em queda

- **WHEN** o valor é 71 e a comparação é 72,8, com `format` `percent`
- **THEN** o cartão mostra "▼ 1,8 p.p."

### Requirement: Indicadores com várias linhas

Um indicador SHALL somar cada medida das linhas recebidas quando `aggregate` for `sum` (padrão) e usar a primeira linha quando for `first`.

#### Scenario: Medidor da meta

- **WHEN** um `gauge` liga `value` a `realizado` e `target` a `meta` do dataset `metas.supervisor`, com os dados falsos do protótipo
- **THEN** o medidor mostra "86,8%" e "da meta de R$ 1.480.000"

### Requirement: Seleção de item

Gráficos, ranking e tabelas SHALL emitir o evento `select` com `{ "field", "value" }` quando a pessoa clica num item.

#### Scenario: Clique numa fatia

- **WHEN** a pessoa clica na fatia "Bebidas" de uma rosca com `category` ligado a `familia`
- **THEN** o widget emite `select` com `{ "field": "familia", "value": "Bebidas" }`

### Requirement: Gráficos acessíveis

Todo gráfico SHALL ter `role="img"` e `aria-label` com o título e um resumo dos dados: quantidade de itens, maior e menor valor.

#### Scenario: Leitor de tela

- **WHEN** um leitor de tela chega ao gráfico de linha do faturamento por dia
- **THEN** ele lê o título, os 14 pontos e o maior e o menor valor formatados

### Requirement: Texto rico sem código de autor

O `rich-text` SHALL desenhar um Markdown restrito (títulos, negrito, itálico, listas, parágrafos e links `https:`) como elementos React. HTML MUST aparecer como texto, e link com outro esquema MUST aparecer como texto sem link.

#### Scenario: Conteúdo com script

- **WHEN** o conteúdo traz `<script>alert(1)</script>` e um link `javascript:`
- **THEN** os dois aparecem como texto e nenhum código é executado

### Requirement: Conteúdo identificado pelo id

O conteúdo de cada widget do catálogo SHALL ficar num elemento com `data-testid` igual ao `id` do widget, para que os testes do contrato de telas encontrem os valores.

#### Scenario: Painel da fase 1

- **WHEN** o painel da fase 1 é exibido com os dados falsos do protótipo
- **THEN** o elemento `kpi-faturamento` mostra "R$ 1.284.300" e "▲ 8,4%", e o `ranking-vendedores` mostra 6 linhas de Ana Prado a Fábio Lins

### Requirement: Controles

Os controles `select`, `date-range`, `search`, `button` e `switch` SHALL ler o valor de `value` e emitir `change` com o novo valor, sem ler nem gravar variáveis direto; o `search` MUST esperar 300 ms depois da última tecla, e o `button` sem `variable` MUST só emitir `click`.

#### Scenario: Busca

- **WHEN** o usuário digita "Ana" no `search` ligado à variável `vendedor`
- **THEN** um único `change` com "Ana" é emitido 300 ms depois da última tecla

### Requirement: Carrossel acessível

O `carousel` SHALL alternar as páginas no intervalo das props, pausar ao passar o mouse ou focar, oferecer botão de pausa e, com `prefers-reduced-motion`, só trocar de página por ação do usuário.

#### Scenario: Movimento reduzido

- **WHEN** o navegador pede movimento reduzido
- **THEN** o carrossel fica na primeira página até o usuário trocar

### Requirement: Datas nas tabelas

O `data-table` SHALL mostrar a célula de um campo de tipo `date` como data, e a de um campo `datetime` como data e hora com minutos, no idioma do provider e no fuso de quem vê. A data sem hora MUST ser a mesma em qualquer fuso. Valor que não é uma data válida MUST aparecer como veio, e o evento `select` MUST levar o valor original.

#### Scenario: Data e hora em português

- **WHEN** o campo `saidaEm`, de tipo `datetime`, vale `2026-12-13T19:17:47Z`, com o provider em pt-BR e o fuso de São Paulo
- **THEN** a célula mostra 13/12/2026 e 16:17, sem os segundos

#### Scenario: Data sem hora

- **WHEN** o campo `dia`, de tipo `date`, vale `2026-12-13` e o navegador está no fuso de São Paulo
- **THEN** a célula mostra 13/12/2026, e não o dia anterior
