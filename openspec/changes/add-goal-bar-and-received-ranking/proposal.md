# Change: Barra de meta com o esperado e ranking na ordem recebida

## Why

O VendaX Cockpit mostra na TV o ritmo de cada equipe: o realizado contra o que se esperava até o último dia útil (VEN-1900, ADR-195 do Cockpit). O servidor calcula tudo, e o painel só desenha. Faltam duas coisas:

- **Ranking que respeita quem calculou.** O `ranking` soma as linhas de mesmo nome, ordena pelo valor e numera de 1 em diante [confirmado: `rankingItems` e `Ranking`, em `web/archboard-react/src/widgets/tabelas/Ranking.tsx`; `itensDoRanking`, no Flutter]. Com percentual, duas pessoas de mesmo nome viram uma com a soma dos percentuais. O empate recebe posições diferentes, e a linha da média da equipe, que não concorre, ganha um número.
- **Meta com o esperado.** `gauge` e `ring-progress` só conhecem `value` e `target` [confirmado: `progresso.tsx`]. Não há onde marcar o esperado de hoje entre o zero e a meta. O `bar` com `target` marca a meta de cada barra, e não um segundo ponto na mesma escala [confirmado: `opcoes.ts`].

A curva do mês, pedida junto, **já existe**: o `line` aceita vários campos em `value`, e o valor nulo não é desenhado [confirmado no código: `tabular`, em `opcoes.ts`]. Basta ligar `esperado` e `realizado`.

## What Changes

- `ranking` ganha a prop `asReceived` (padrão `false`, o comportamento de hoje) e o papel opcional `position`.
  - Ligada: uma linha por linha recebida, na ordem recebida, sem somar. Linha sem valor aparece com "—".
  - Com `position` ligado, a posição é a do campo, e vazia quando ele é nulo. Sem ele, numera na ordem recebida.
- Widget novo `goal-bar`, na categoria dos indicadores: barra de zero até `target`, preenchida até `value`, com uma marca em `expected`, que é opcional.
  - O texto mostra o percentual da meta e, com `expected`, o percentual esperado.
  - Acima da meta, a barra fica cheia e o texto mostra o percentual real. Sem `value`, a barra fica vazia e o texto é "—".
  - Uma cor só, a primeira da paleta. Cor por faixa fica fora: o limite é regra do hospedeiro, e o tema não tem cor de atenção [confirmado: `tokens.ts` só tem `positive` e `negative`].
- Os dois valem também no `archboard_flutter`.

## Impact

- Specs: `widgets` (dois requisitos novos).
- Documentos: RFC-003, seção 4.1 (tabela dos widgets), e o guia `site/docs/usar/widgets.md`.
- Código: `web/archboard-react` (`Ranking.tsx`, widget novo, catálogo, ícone e textos nos três idiomas) e `flutter/archboard_flutter` (`tabelas.dart`, widget novo e textos). Sem mudança no núcleo Java nem no formato do painel.
- Compatibilidade: painel que já usa `ranking` continua igual.
- Protótipo: o `goal-bar` é elemento novo de tela; entra no protótipo antes do código (tarefa 1.1).
- Publicação: versões de `@archbase/archboard-react` e `archboard_flutter`, com a confirmação do decisor.
