# Exemplos do esquema do painel

Corpus do teste de concordância (ADR-016): o validador do núcleo e o JSON Schema canônico têm de dar o mesmo veredito em cada arquivo.

| Pasta | Esquema | Fase estrutural do núcleo | Validação completa do núcleo |
| --- | --- | --- | --- |
| `validos/` | válido | válido | válido |
| `invalidos/` | inválido | inválido | inválido |
| `invalidos-semanticos/` | válido | válido | inválido (regra do núcleo fora do esquema, como id repetido) |

Cada arquivo de `invalidos/` quebra uma regra só; o nome diz qual, e `invalidos-esperado.json` dá o caminho JSON e o código que o núcleo tem de acusar. `validos/vendas-do-mes.json` é o painel do protótipo, com os mesmos ids de widget (`w1` a `w9`) e datasets do contrato de telas.
