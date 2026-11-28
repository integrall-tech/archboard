# Change: Datasets HTTP e de tempo real

## Why

Parte dos indicadores vem de APIs, e os telões precisam de dados que chegam por WebSocket ou MQTT. As duas fontes exigem cuidado de segurança próprio: chamadas de saída a partir do servidor e conexões de longa duração.

## What Changes

- Adiciona o tipo de dataset `http`, com lista de hosts permitidos e mapeamento de resposta.
- Adiciona o tipo `stream` para WebSocket e MQTT, com ponte no servidor.
- Adiciona o canal SSE `/streams/{dataset}` e o suporte a `stream` no visualizador.
- Adiciona cofre de segredos de conexão e telas de conexão HTTP e de stream.
- Adiciona limites por tenant para assinaturas e mensagens.

## Impact

- Specs novas: `realtime-data`.
- Referências: ADR-007, ADR-011; RFC-002.
- Saída verificável: um telão com contador atualizado por MQTT, sem credencial do broker no navegador.
