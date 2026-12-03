# ADR-008 — Expressões restritas no blueprint, sem JavaScript livre

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O blueprint precisa de condições e transformações. O DataVisool permite scripts dinâmicos. [confirmado] No nosso caso, o painel escrito por um autor roda no navegador de outros usuários do tenant, dentro da sessão do produto hospedeiro.

## Decisão

Os nós de condição e transformação usam uma linguagem de expressões própria, avaliada por interpretador nosso, sem `eval` nem `Function`.

A linguagem oferece:

- literais, acesso a campos (`valor.total`), índices;
- comparadores, lógicos, aritmética;
- funções puras de texto, número, data e lista (`formatar`, `somar`, `filtrar`, `hoje`);
- leitura de variáveis globais.

A linguagem não oferece: acesso ao DOM, rede, armazenamento, laços sem limite, definição de funções.

O interpretador é código próprio, escrito à mão, em três linguagens: TypeScript (visualizador web), Java (validação no núcleo ao salvar) e Dart (visualizador Flutter, ADR-014). Os três compartilham uma gramática única e uma suíte de casos de conformidade em arquivo.

O hospedeiro pode registrar funções puras adicionais por um ponto de extensão, nas três linguagens. É o caminho para casos específicos sem abrir script livre.

Limites configuráveis (ADR-015): passos por disparo, profundidade de expressão e tamanho de lista.

## Adendo de 02/12/2026 (pacote `add-blueprint`)

Detalhes aprovados pelo decisor antes da implementação. A referência completa fica em `docs/referencia/linguagem-de-expressoes.md`.

1. **Sem spike de biblioteca.** A recusa de biblioteca pronta (alternativas, abaixo) continua valendo; a tarefa de spike do pacote é fechada por este ADR.
2. **O que a expressão enxerga:** `valor` (o dado que chegou pela porta do nó) e `variaveis.<chave>`. Qualquer outro nome no nível de cima é recusado ao validar.
3. **Predicado de lista.** `filtrar`, `mapear`, `algum` e `todos` recebem um predicado de uma expressão só (`x => x.total > 100`), sem nome nem recursão, válido só como argumento. Não é definição de função no sentido do ADR.
4. **Limites por contagem, não por tempo.** Profundidade, operações por avaliação (`blueprint.max-expression-ops`) e tamanho de lista (`blueprint.max-list-size`), para o resultado ser igual em qualquer máquina e nos dois interpretadores.
5. **Dart depois.** Neste pacote, TypeScript e Java. A suíte de conformidade fica em arquivo JSON (`schema/expressoes/conformidade.json`), pronta para o interpretador Dart do pacote `add-flutter-renderer`.

## Consequências

- Um painel não consegue roubar sessão nem chamar serviços por conta própria.
- Três interpretadores para manter iguais; a suíte de conformidade é obrigatória no CI.
- Casos muito específicos ficam sem solução no blueprint e viram widget ou dataset.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| JavaScript em sandbox (iframe, worker) | Superfície de ataque maior e difícil de auditar |
| Biblioteca de expressões pronta | Não há uma com a mesma semântica em TypeScript, Java e Dart; `expr-eval` (MIT) está sem publicação desde 2022 [confirmado no npm] |
