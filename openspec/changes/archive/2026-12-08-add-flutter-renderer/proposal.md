# Change: Renderizador Flutter nativo

## Why

Os apps dos produtos são em Flutter, e a decisão é exibir os painéis com widgets nativos já na v1, em vez de WebView (ADR-014).

## What Changes

- Cria o pacote Dart `archboard_flutter` com o visualizador nativo.
- Gera os tipos Dart a partir do JSON Schema do painel.
- Implementa os layouts em grade e em canvas, os widgets do catálogo cobertos pelo ADR-014, tema, dados, variáveis, filtros e filtro cruzado.
- Implementa o interpretador de expressões em Dart, sob a mesma suíte de conformidade, e o motor de blueprint.
- Implementa o cliente de tempo real e o cache offline da última publicação.
- Adiciona ao contrato de widget o campo de plataformas suportadas e o aviso correspondente no editor.
- Adiciona o comportamento configurável para widget sem versão nativa.

## Impact

- Specs novas: `flutter-viewer`.
- Referências: ADR-008, ADR-011, ADR-012, ADR-014, ADR-015; RFC-003, RFC-005.
- Depende de: `add-viewer-and-widgets`, `add-free-canvas`, `add-http-and-stream-datasets`, `add-blueprint`.
- Contrato de tela: as telas `viewer` e `display` do protótipo, com os mesmos dados falsos, valem para o app.
