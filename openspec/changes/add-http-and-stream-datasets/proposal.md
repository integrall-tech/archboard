# Change: Datasets HTTP e de tempo real

## Why

Parte dos indicadores vem de APIs, e os telões precisam de dados que chegam por WebSocket ou MQTT. As duas fontes exigem cuidado de segurança próprio: chamadas de saída a partir do servidor e conexões de longa duração.

## What Changes

- Adiciona o tipo de dataset `http`, com lista de hosts permitidos e mapeamento de resposta.
- Adiciona o tipo `stream` para WebSocket (no núcleo) e MQTT (módulo opcional `archboard-mqtt`), com ponte no servidor.
- Adiciona o canal SSE `/streams/{dataset}` (e `/display/streams/{dataset}` para o telão pelo link) e o suporte a `stream` no visualizador.
- Generaliza as conexões por tipo (`jdbc`, `http`, `websocket`, `mqtt`), com o segredo cifrado da fundação, e adiciona as telas de conexão HTTP e de stream.
- Adiciona limites por tenant para assinaturas e mensagens.

## Impact

- Specs novas: `realtime-data`.
- Specs alteradas: `data-access` (canal de tempo real pelo link de exibição).
- Referências: ADR-007, ADR-011 (e adendo), ADR-024 (adendo), ADR-025; RFC-002, RFC-005.
- Artefato publicado novo: `archboard-mqtt`.
- Saída verificável: um telão com contador atualizado por MQTT, sem credencial do broker no navegador.
