# Tasks: add-flutter-renderer

## 1. Pacote

- [ ] 1.1 Criar `flutter/archboard_flutter` e o app de exemplo
- [ ] 1.2 Gerar os tipos Dart a partir do JSON Schema
- [ ] 1.3 Cliente da API com token fornecido pelo app e tratamento de `problem+json`
- [ ] 1.4 Conferir o arquivo LICENSE das dependências Dart e registrar em `THIRD_PARTY.md`
- [ ] 1.5 Internacionalização em pt-BR, en-US e es

## 2. Visualizador

- [ ] 2.1 Widget `ArchBoardViewer` por identificador de publicação, sem estado global
- [ ] 2.2 Layout em grade com escolha de breakpoint pelo tamanho da tela
- [ ] 2.3 Layout em canvas com escala e modo de tela cheia
- [ ] 2.4 Registro de widgets por `type`, aberto a widgets do app
- [ ] 2.5 Estados de carregamento, vazio e erro por widget
- [ ] 2.6 Agendador de dados compartilhado e atualização automática, pausada em segundo plano
- [ ] 2.7 Tema claro, escuro e herdado do app; paletas

## 3. Widgets

- [ ] 3.1 Indicadores
- [ ] 3.2 Gráficos, incluindo funil por desenho próprio
- [ ] 3.3 Tabela de dados e ranking
- [ ] 3.4 Conteúdo, controles e estrutura
- [ ] 3.5 Widgets de telão
- [ ] 3.6 Mapa coroplético a partir do GeoJSON registrado
- [ ] 3.7 Comportamento para tipo sem versão nativa, conforme `mobile.unsupported-widget`

## 4. Interações

- [ ] 4.1 Variáveis globais, filtros globais e filtro cruzado
- [ ] 4.2 Interpretador de expressões em Dart
- [ ] 4.3 Execução da suíte de conformidade de `schema/` no CI
- [ ] 4.4 Motor de blueprint com os nove tipos de nó e limite de passos
- [ ] 4.5 Navegação por rotas declaradas pelo app

## 5. Tempo real e offline

- [ ] 5.1 Cliente SSE e WebSocket atrás da mesma interface
- [ ] 5.2 Aplicação de `replace` e `append`
- [ ] 5.3 Cache local da última publicação e dos últimos dados, com hora da atualização

## 6. Contrato de widget e editor

- [ ] 6.1 Campo de plataformas suportadas na definição de widget
- [ ] 6.2 Aviso no editor web quando o painel usa widget sem versão nativa

## 7. Testes

- [ ] 7.1 Testes de imagem por widget, nos dois temas, com os dados falsos do protótipo
- [ ] 7.2 Comparação web × Flutter das telas `viewer` e `display`
- [ ] 7.3 Teste em tela pequena, tablet e TV
- [ ] 7.4 Teste offline e de retorno da conexão
