# Tasks: add-free-canvas

## 1. Modelo e visualizador

- [ ] 1.1 Estender o esquema com `layout.mode = canvas` e `placement` em pixels
- [ ] 1.2 Visualizador: tela de tamanho fixo escalada com `contain`, `cover` ou `stretch`
- [ ] 1.3 Modo de tela cheia e ocultação do cursor em exibição

## 2. Motor de canvas

- [ ] 2.1 Seleção simples, múltipla e por área
- [ ] 2.2 Arrasto e redimensionamento com teclas modificadoras
- [ ] 2.3 Rotação
- [ ] 2.4 Guias e encaixe em bordas, centros e espaçamentos iguais
- [ ] 2.5 Alinhar e distribuir
- [ ] 2.6 Agrupar, desagrupar e editar dentro do grupo
- [ ] 2.7 Ordem de empilhamento
- [ ] 2.8 Réguas, zoom e panorâmica
- [ ] 2.9 Movimento por teclado em passos de 1 e 10 pixels

## 3. Editor

- [ ] 3.1 Seletor de modo ao criar o painel e ação de converter
- [ ] 3.2 Campos de posição, tamanho e rotação no painel direito
- [ ] 3.3 Lista de camadas refletindo grupos e ordem
- [ ] 3.4 Predefinições de tamanho de tela

## 4. Widgets de telão

- [ ] 4.1 `frame`, `panel-title`, `backdrop`
- [ ] 4.2 Paleta escura de telão para gráficos

## 5. Exibição

- [ ] 5.1 Token de exibição com escopo fixo, validade e revogação
- [ ] 5.2 Tela de gestão de links de exibição

## 6. Testes

- [ ] 6.1 Testes unitários do motor: encaixe, alinhamento, rotação
- [ ] 6.2 E2E das telas `designer-canvas` e `display` do contrato
- [ ] 6.3 Teste de desempenho com 150 widgets no canvas
