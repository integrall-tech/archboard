# ADR-004 — Dois modos de layout sobre um catálogo único de widgets

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

Há dois usos distintos: painéis do dia a dia, vistos em computador, tablet e celular, e telões de tamanho fixo. O DataVisool cobre só o segundo (canvas livre). [confirmado]

## Decisão

Cada painel declara um modo em `layout.mode`:

- `grid`: grade responsiva de 24 colunas, posição em células por breakpoint (`lg`, `md`, `sm`, `xs`).
- `canvas`: tela de tamanho fixo (padrão 1920×1080), posição em pixels, rotação e ordem de empilhamento, escalada na exibição.

Os widgets são os mesmos nos dois modos. O renderizador de um widget recebe só largura e altura e não sabe em que modo está. O que muda é o bloco `placement` de cada widget e as ferramentas do editor.

Um painel tem um modo só. Converter é ação explícita que gera novo `placement`.

## Consequências

- Um catálogo, um contrato de widget, um formato de painel.
- O editor tem dois motores de posicionamento para manter.
- Widgets decorativos de telão ficam disponíveis na grade, mas a biblioteca os agrupa em categoria própria.
- No modo `canvas`, o visualizador móvel só escala; não há reorganização.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Só canvas livre | Não responde em tablet e celular |
| Só grade | Não atende telão com composição livre |
