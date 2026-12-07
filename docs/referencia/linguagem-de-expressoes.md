# Linguagem de expressões do blueprint

Referência da linguagem restrita dos nós `condition`, `transform`, `variable` e `navigate` (ADR-008 e adendo; RFC-004, seção 1.3). É a mesma nos interpretadores TypeScript (visualizador), Java (validação no núcleo) e Dart (visualizador Flutter, `flutter/archboard_flutter/lib/src/blueprint/expressoes.dart`) [confirmado: os três rodam a suíte no CI]. A suíte de conformidade em `schema/expressoes/conformidade.json` define o comportamento: um caso que dá resultado diferente em dois interpretadores falha o CI.

A linguagem não executa JavaScript, não acessa o navegador, a rede nem o armazenamento, não tem laço, atribuição nem definição de função.

## 1. O que a expressão enxerga

| Nome | O que é |
| --- | --- |
| `valor` | O dado que chegou pela porta de entrada do nó: a linha clicada, o valor de um controle, a mensagem de tempo real |
| `variaveis.<chave>` | O valor atual de uma variável global do painel |

Qualquer outro nome no nível de cima (`window`, `document`, `fetch`, `globalThis`…) é erro ao validar, no editor e no núcleo.

## 2. Gramática

```
expressao  := ou
ou         := e (("ou" | "||") e)*
e          := nao (("e" | "&&") nao)*
nao        := ("não" | "nao" | "!") nao | comparacao
comparacao := soma (("==" | "!=" | "<" | "<=" | ">" | ">=") soma)?
soma       := produto (("+" | "-") produto)*
produto    := unario (("*" | "/" | "%") unario)*
unario     := "-" unario | posfixo
posfixo    := primario ("." nome | "[" expressao "]" | "(" argumentos? ")")*
primario   := numero | texto | "verdadeiro" | "falso" | "nulo"
            | "[" (expressao ("," expressao)*)? "]"
            | nome | predicado | "(" expressao ")"
predicado  := nome "=>" expressao          (só como argumento de função de lista)
argumentos := expressao ("," expressao)*
numero     := dígitos ("." dígitos)?
texto      := '"' … '"' | "'" … "'"         (escapes \\ \" \' \n \t)
nome       := letra (letra | dígito | "_")*
```

- Comparação não se encadeia: `a < b < c` é erro.
- Chamada só de função da seção 4: `valor.total()` é erro.
- `nome => expressao` só vale como argumento de `filtrar`, `mapear`, `algum` e `todos`. O predicado não tem nome, não é recursivo e enxerga o próprio parâmetro, `valor` e `variaveis`.

## 3. Valores e regras

- **Tipos:** número (ponto flutuante de 64 bits), texto, booleano, nulo, lista e objeto (só lido, vindo de `valor` ou `variaveis`).
- **Campo ausente** ou acesso sobre `nulo` resulta em `nulo`, sem erro: `valor.cliente.nome` com `cliente` nulo é `nulo`.
- **Propriedades proibidas:** `constructor`, `__proto__`, `prototype` e qualquer nome que comece com `__` são erro de validação, também entre colchetes com texto literal. Com texto calculado, o acesso dá `nulo`.
- **Aritmética:** só números; `+` entre textos concatena; número com texto é erro de execução. Divisão por zero é erro de execução.
- **Igualdade** compara valor e tipo (`1 == "1"` é `falso`); listas e objetos não se comparam.
- **Lógicos** aceitam só booleanos e avaliam em curto-circuito; `não` também só booleano.
- **Verdadeiro da condição:** o nó `condition` segue por `true` só quando o resultado é exatamente `verdadeiro`.

## 4. Funções

| Grupo | Funções |
| --- | --- |
| Condição | `se(cond, a, b)` |
| Texto | `maiusculas(t)`, `minusculas(t)`, `contem(t, parte)`, `tamanho(t)`, `texto(x)`, `formatar(numero, casas)` |
| Número | `arredondar(n, casas?)`, `abs(n)`, `min(a, b)`, `max(a, b)`, `numero(t)` |
| Lista | `somar(l)`, `media(l)`, `contar(l)`, `primeiro(l)`, `ultimo(l)`, `filtrar(l, x => …)`, `mapear(l, x => …)`, `algum(l, x => …)`, `todos(l, x => …)`, `tamanho(l)` |
| Data | `hoje()` (data `AAAA-MM-DD` no fuso do navegador ou do servidor), `agora()` (data e hora ISO) |

`formatar` usa ponto decimal e não depende de idioma, para o resultado ser igual nos interpretadores. A formatação para exibição é do widget. O hospedeiro pode registrar funções puras adicionais pelo ponto de extensão do ADR-008, nos dois interpretadores.

## 5. Limites

| Limite | Parâmetro (RFC-005) | Padrão |
| --- | --- | --- |
| Profundidade da árvore da expressão | `blueprint.max-expression-depth` | 32 |
| Operações por avaliação (cada nó da árvore, cada item visitado por função de lista) | `blueprint.max-expression-ops` | 10 000 |
| Tamanho de lista criada ou percorrida | `blueprint.max-list-size` | 1000 |
| Passos por disparo do blueprint | `blueprint.max-steps` | 200 |

Os limites contam operações, e não tempo, para o resultado ser o mesmo em qualquer máquina. Estourar um limite é erro de execução, registrado no console do painel; o painel continua utilizável.

## 6. Erros

- **De validação**, ao digitar no editor e ao salvar no núcleo: sintaxe, nome desconhecido, função desconhecida, número errado de argumentos, propriedade proibida, profundidade. Código `blueprint.expression.invalid`, com a posição.
- **De execução**, no visualizador: tipo incompatível, divisão por zero, limite estourado. O disparo para naquele nó e o erro vai ao console.
