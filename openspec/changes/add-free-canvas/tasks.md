# Tasks: add-free-canvas

## 0. Especificação

- [x] 0.1 ADR-024 (link de exibição), adendo ao ADR-022 (filhos no canvas), RFC-002, RFC-003 (seções 4.1, 5.2 e 6) e RFC-004

## 1. Modelo e visualizador

- [x] 1.1 Núcleo: filho de estrutura com `placement` de canvas relativo ao pai e `fit` restrito a `contain`, `cover` e `stretch` (o núcleo não tem catálogo de tipos; os widgets de telão ficam no grupo 4)
- [x] 1.2 Visualizador: tela de tamanho fixo escalada com `contain`, `cover` ou `stretch`, com rotação e camadas
- [x] 1.3 Fundo do painel em cor ou gradiente; paleta `display`
- [x] 1.4 Modo de tela cheia e ocultação do cursor em exibição

## 2. Motor de canvas

- [x] 2.1 Seleção simples, múltipla e por área
- [x] 2.2 Arrasto e redimensionamento com teclas modificadoras
- [x] 2.3 Rotação
- [x] 2.4 Guias e encaixe em bordas, centros e espaçamentos iguais
- [x] 2.5 Alinhar e distribuir
- [x] 2.6 Agrupar, desagrupar e editar dentro do grupo
- [x] 2.7 Ordem de empilhamento
- [x] 2.8 Réguas, zoom e panorâmica
- [x] 2.9 Movimento por teclado em passos de 1 e 10 pixels

## 3. Editor

- [x] 3.1 Tela `designer-canvas` no `DashboardEditor`, com cabeçalho e painéis compartilhados
- [x] 3.2 Criação de painel em canvas na lista, com as predefinições, e ação de converter entre modos
- [x] 3.3 Campos de posição, tamanho e rotação no painel direito
- [x] 3.4 Lista de camadas refletindo grupos, ordem, bloqueio e ocultação

## 4. Widgets de telão

- [x] 4.1 `panel-title`, `frame`, `backdrop`

## 5. Exibição

- [x] 5.1 Núcleo: `DisplayLinkStore`, migração `V4`, criação, lista e revogação, escopo fixo e validade (ADR-024)
- [x] 5.2 Núcleo: `GET /display/release` e `POST /display/data` com `Authorization: Display`
- [x] 5.3 React: `DashboardDisplay` (token pelo fragmento, tela cheia, cursor, aviso de acesso encerrado)
- [ ] 5.4 Tela de gestão de links de exibição

## 6. Testes

- [ ] 6.1 Testes unitários do motor: encaixe, alinhamento, rotação, grupos
- [ ] 6.2 E2E das telas `designer-canvas` e `display` do contrato, com a comparação com o protótipo
- [ ] 6.3 Teste de desempenho com 150 widgets no canvas
