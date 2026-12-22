## 1. Núcleo

- [x] 1.1 `ParamSpec` com `options` (`value`, `label` opcional), lidas de `params[].options` nas definições e aceitas no `DatasetContract`; recusa de opção vazia, repetida ou em tipo diferente de `string` e `stringList`, com teste
- [x] 1.2 Chamada de dados recusa valor fora das opções com `data.param.invalid-option` (`problem+json`, com `name` e `value`), com teste; mensagens em pt-BR, en-US e es
- [x] 1.3 Catálogo `/datasets` com as opções, com teste da API

## 2. React

- [x] 2.1 Aba de dados: lista de escolha para `string` com opções, escolha múltipla para `stringList` com opções, interruptor para `boolean`; referência a variável preservada, com teste
- [x] 2.2 Tela de datasets mostra as opções do parâmetro, com teste
- [x] 2.3 README e RFC-002 com `params[].options`

## 3. Publicação

- [x] 3.1 Java e `@archbase/archboard-react` 0.9.0 (tags `java-v0.9.0` e `react-v0.9.0`, com a confirmação do decisor, 21/12/2026)
