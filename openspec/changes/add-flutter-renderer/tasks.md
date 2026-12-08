# Tasks: add-flutter-renderer

Aprovado pelo decisor em 05/12/2026, em duas fases publicadas (cada uma por tag `flutter-v*`):

- **Fase A**, o que o painel comercial pede no app: 1.x, 2.1, 2.2, 2.4 a 2.7, 3.1 a 3.3, 3.7, 4.1, 5.3 e o CI.
- **Fase B**, o resto: 2.3, 3.4 a 3.6, 4.2 a 4.5, 5.1, 5.2, 6.x e 7.x.

Widget sem versão nativa na Fase A segue `mobile.unsupported-widget` (aviso por padrão). Decisões: `fl_chart` para os
gráficos (LICENSE conferido na 1.4), pacotes oficiais do Flutter para o cache, clientes SSE e WebSocket próprios sobre o
`dart:io`, publicação no pub.dev como `archboard_flutter` (conta e publisher do decisor) e um job Flutter obrigatório no
CI.

## 1. Pacote

- [x] 1.1 Criar `flutter/archboard_flutter` e o app de exemplo
- [x] 1.2 Gerar os tipos Dart a partir do JSON Schema
- [x] 1.3 Cliente da API com token fornecido pelo app e tratamento de `problem+json`
- [x] 1.4 Conferir o arquivo LICENSE das dependências Dart e registrar em `THIRD_PARTY.md`
- [x] 1.5 Internacionalização em pt-BR, en-US e es

## 2. Visualizador

- [x] 2.1 Widget `ArchBoardViewer` por identificador de publicação, sem estado global
- [x] 2.2 Layout em grade com escolha de breakpoint pelo tamanho da tela
- [x] 2.3 Layout em canvas com escala e modo de tela cheia
- [x] 2.4 Registro de widgets por `type`, aberto a widgets do app
- [x] 2.5 Estados de carregamento, vazio e erro por widget
- [x] 2.6 Agendador de dados compartilhado e atualização automática, pausada em segundo plano
- [x] 2.7 Tema claro, escuro e herdado do app; paletas

## 3. Widgets

- [x] 3.1 Indicadores
- [x] 3.2 Gráficos, incluindo funil por desenho próprio
- [x] 3.3 Tabela de dados e ranking
- [x] 3.4 Conteúdo, controles e estrutura
- [x] 3.5 Widgets de telão
- [x] 3.6 Mapa coroplético a partir do GeoJSON registrado
- [x] 3.7 Comportamento para tipo sem versão nativa, conforme `mobile.unsupported-widget`

## 4. Interações

- [x] 4.1 Variáveis globais, filtros globais e filtro cruzado
- [x] 4.2 Interpretador de expressões em Dart
- [x] 4.3 Execução da suíte de conformidade de `schema/` no CI
- [x] 4.4 Motor de blueprint com os nove tipos de nó e limite de passos
- [x] 4.5 Navegação por rotas declaradas pelo app

## 5. Tempo real e offline

- [x] 5.1 Cliente SSE e WebSocket atrás da mesma interface (o servidor só oferece SSE, ADR-011, adendo, item 5: o
  transporte fica atrás de `AbrirCanal`, e o `websocket` entra ali quando o servidor tiver)
- [x] 5.2 Aplicação de `replace` e `append`
- [x] 5.3 Cache local da última publicação e dos últimos dados, com hora da atualização

## 6. Contrato de widget e editor

- [x] 6.1 Campo de plataformas suportadas na definição de widget
- [x] 6.2 Aviso no editor web quando o painel usa widget sem versão nativa

## 7. Testes

- [x] 7.1 Testes de imagem por widget, nos dois temas, com os dados falsos do protótipo
- [ ] 7.2 Comparação web × Flutter das telas `viewer` e `display`
- [ ] 7.3 Teste em tela pequena, tablet e TV
- [ ] 7.4 Teste offline e de retorno da conexão
