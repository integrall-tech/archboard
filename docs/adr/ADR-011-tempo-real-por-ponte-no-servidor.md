# ADR-011 — Tempo real por ponte no servidor

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

Painéis de telão precisam de dados que chegam por WebSocket ou MQTT. No DataVisool, o navegador conecta direto ao broker. [confirmado] Isso expõe endereço e credencial do broker e impede aplicar escopo por tenant.

## Decisão

1. O dataset `stream` descreve a origem (WebSocket ou MQTT, tópico, formato) e fica no servidor, com segredo no `ConnectionRegistry`.
2. O núcleo mantém uma assinatura por dataset ativo e a compartilha entre os espectadores.
3. O cliente assina um canal do nosso servidor: `GET /api/archboard/v1/streams/{dataset}`. O transporte é configuração da instalação, `sse` (padrão) ou `websocket`; as duas implementações ficam atrás da mesma interface no núcleo e no cliente.
4. Cada mensagem passa pelo filtro de escopo do dataset antes de sair.
5. O dataset declara o modo de entrega: `replace` (substitui os dados do widget) ou `append` com janela máxima.
6. Limites por tenant, configuráveis (ADR-015): assinaturas simultâneas e mensagens por segundo. Acima do limite, o servidor amostra e avisa o widget.
7. O teste de carga com 200 espectadores valida o padrão; não é mais condição para decidir.

## Consequências

- Nenhum broker ou segredo chega ao navegador.
- O modo embarcado herda a autenticação do hospedeiro no canal SSE.
- O servidor passa a ter estado de conexão; em cluster, cada nó mantém as próprias assinaturas.
- SSE é só servidor→cliente, o que basta: o painel não publica em tópicos na v1.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Navegador direto no broker | Expõe credencial e ignora escopo |
| Polling curto | Carga alta e atraso visível em telão |
