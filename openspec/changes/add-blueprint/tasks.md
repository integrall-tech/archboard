# Tasks: add-blueprint

## 0. Especificação

- [x] 0.1 Referência da linguagem (`docs/referencia/linguagem-de-expressoes.md`), adendo ao ADR-008, RFC-004 (seção 1.3), RFC-005 (`blueprint.max-expression-ops`, `blueprint.max-list-size`) e cenários da spec

## 1. Linguagem de expressões

- [x] 1.1 Gramática e documento de referência
- [x] 1.2 Spike de biblioteca pronta: fechado pelo ADR-008 (alternativas recusadas) e pelo adendo
- [x] 1.3 Interpretador TypeScript sem `eval` nem `Function`
- [x] 1.4 Interpretador Java para validação ao salvar
- [x] 1.5 Suíte de conformidade em `schema/expressoes/conformidade.json`, executada pelos dois interpretadores no CI
- [x] 1.6 Limites: profundidade, operações por avaliação e tamanho de lista (parâmetros do catálogo)

## 2. Modelo e validação

- [x] 2.1 Estender o esquema com os nós (`kind` e configuração de cada um) e as ligações (`from`, `to` com porta); `popupOnly` no widget `group`
- [x] 2.2 Validador no núcleo: tipos de nó, portas existentes (as de widget só no formato; o editor confere a definição, 3.5), expressões válidas, ciclos só com `timer`, destino de `navigate` (rota do catálogo ou painel publicado)
- [x] 2.3 Validação na publicação: também nós órfãos (widget removido)

## 3. Editor

- [x] 3.1 Spike do `@xyflow/react` 13 (ADR-010) com React 19 e Mantine; licenças conferidas
- [x] 3.2 Canvas de nós com arrastar, ligar, excluir e zoom, no contrato da tela `blueprint` (`blueprint-canvas`, `blueprint-props`, `node-{id}`)
- [x] 3.3 Paleta de nós e lista de widgets do painel
- [x] 3.4 Painel de propriedades do nó, com editor de expressão e validação ao digitar
- [x] 3.5 Portas de widget geradas das `actions` e `events` da definição, mais `recarregar`
- [x] 3.6 Ligação recusada quando cria ciclo sem `timer`; nós órfãos destacados

## 4. Execução

- [x] 4.0 Parâmetros do blueprint em `/settings/effective` e `/settings/viewer`, e `GET /display/settings` para o telão (ADR-023 e ADR-024, adendos de 03/12/2026)
- [x] 4.1 Motor de execução no visualizador
- [x] 4.2 Limite de `blueprint.max-steps` passos por disparo
- [ ] 4.3 Console de depuração na pré-visualização
- [ ] 4.4 `visibility` sem reorganizar a grade; `popup` de grupo (`popupOnly`) ou de outro painel publicado
- [ ] 4.5 `navigate` por `onNavigate` do visualizador, só com rotas de `blueprint.navigate-routes` ou painéis publicados
- [ ] 4.6 `stream` pelo canal do widget referenciado; `recarregar` em todo widget com dataset

## 5. Testes

- [ ] 5.1 Teste por tipo de nó
- [ ] 5.2 Tentativas de escape da linguagem de expressões
- [ ] 5.3 E2E da tela `blueprint` do contrato, com a comparação com o protótipo
