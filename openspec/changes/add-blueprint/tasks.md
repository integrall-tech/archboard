# Tasks: add-blueprint

## 1. Linguagem de expressões

- [ ] 1.1 Gramática e documento de referência
- [ ] 1.2 Spike: avaliar biblioteca pronta com par Java e licença permissiva; registrar no ADR-008
- [ ] 1.3 Interpretador TypeScript sem `eval` nem `Function`
- [ ] 1.4 Interpretador Java para validação ao salvar
- [ ] 1.5 Suíte de conformidade em arquivo, executada pelos dois interpretadores no CI
- [ ] 1.6 Limites: profundidade, tamanho de lista, tempo

## 2. Modelo e validação

- [ ] 2.1 Estender o esquema com `blueprint.nodes` e `blueprint.edges`
- [ ] 2.2 Validador: portas existentes, tipos compatíveis, ciclos só com `timer`, referências a widgets existentes
- [ ] 2.3 Validação incluída na verificação de publicação

## 3. Editor

- [ ] 3.1 Spike e escolha da biblioteca de editor de nós (ADR-010)
- [ ] 3.2 Canvas de nós com arrastar, ligar, excluir, zoom
- [ ] 3.3 Paleta de nós e lista de widgets do painel
- [ ] 3.4 Painel de propriedades do nó, com editor de expressão e validação ao digitar
- [ ] 3.5 Portas de widget geradas a partir de `actions` e `events` da definição

## 4. Execução

- [ ] 4.1 Motor de execução no visualizador
- [ ] 4.2 Limite de 200 passos por disparo
- [ ] 4.3 Console de depuração no modo de pré-visualização
- [ ] 4.4 Popup de grupo ou de outro painel
- [ ] 4.5 Navegação restrita a rotas declaradas pelo hospedeiro e a painéis publicados

## 5. Testes

- [ ] 5.1 Teste por tipo de nó
- [ ] 5.2 Tentativas de escape da linguagem de expressões
- [ ] 5.3 E2E da tela `blueprint` do contrato
