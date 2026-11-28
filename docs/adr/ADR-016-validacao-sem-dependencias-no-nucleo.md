# ADR-016 — Validação de SQL e de painel sem novas dependências no núcleo

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O ADR-003 limita `archboard-core` ao JDK e a uma biblioteca de JSON. Duas validações pareciam pedir bibliotecas a mais:

- a RFC-002 pedia SQL "analisado por parser SQL"; o JSqlParser tem licença dupla LGPL/Apache;
- o ADR-012 pede validação do painel contra o JSON Schema; o validador usual é o networknt json-schema-validator (Apache-2.0).

## Decisão

1. A biblioteca de JSON do núcleo é o Jackson (Apache-2.0).
2. **SQL:** o núcleo usa um analisador léxico próprio, não um parser. Ele reconhece literais de texto, identificadores entre aspas, dollar-quoting e comentários de linha e de bloco; exige uma única instrução, iniciada por `select` ou `with`; recusa `;` fora de literal. O dialeto é parâmetro do analisador, porque a fonte pode não ser PostgreSQL.
3. A segurança de datasets `sql` não depende do analisador. Depende da transação somente leitura imposta pelo núcleo, do bind de parâmetros e da inspeção de privilégios da conexão (RFC-002, seção 5).
4. **Painel:** o núcleo não tem validador genérico de JSON Schema. Ele valida pelo modelo tipado gerado do esquema, mais regras explícitas, com erro por caminho JSON.
5. Um teste de build usa o networknt, em escopo de teste, para provar sobre um conjunto de painéis válidos e inválidos que o validador do núcleo e o esquema concordam.
6. O gerador de classes (jsonschema2pojo, Apache-2.0) roda só no build. As classes geradas preservam campos desconhecidos.
7. O script de geração fica em `schema/`. A saída TypeScript vai para `schema/generated/ts`, e a Dart seguirá o mesmo caminho. O CI falha se o gerado estiver desatualizado em relação ao esquema.

## Consequências

- O ADR-003 fica intacto: nenhuma dependência de produção nova no núcleo.
- O analisador léxico é código nosso e precisa de testes por dialeto, incluindo tentativas de escape por comentário e por literal.
- Uma regra nova no esquema exige a regra correspondente no validador; o teste de concordância acusa o esquecimento.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| JSqlParser no núcleo | Licença dupla com LGPL e dependência a mais para um ganho que a transação somente leitura já dá |
| networknt em produção | Quebra a regra do ADR-003 sem necessidade |
