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

## Adendo de 02/12/2026 (pacote `add-http-and-stream-datasets`)

1. **Canal.** `GET /api/archboard/v1/streams/{dataset}?releaseId=…&widgetId=…` (ou `dashboardId` em edição), com a mesma conferência da chamada de dados: o widget existe no painel ou na publicação e usa o dataset (RFC-002, seção 4). Dataset `stream` não tem parâmetros de autor na v1: o tópico é fixo, e o escopo é aplicado por mensagem.
2. **Estado inicial.** O servidor guarda, por dataset, a última mensagem (`replace`) ou a janela (`append`) e a envia ao espectador que conecta, já filtrada pelo escopo dele. O telão não fica vazio à espera da primeira mensagem.
3. **Escopo por mensagem.** O dataset `stream` indica o campo da mensagem com o tenant e, se houver, o campo com o atributo de escopo. Mensagem sem o campo, ou com outro valor, não sai para aquele espectador.
4. **Cliente por `fetch`.** O pacote React lê o SSE por `fetch` com corpo em fluxo, não por `EventSource`: o `EventSource` não envia o cabeçalho `Authorization`, de que precisam tanto o token do hospedeiro quanto o link de exibição (ADR-024). A retomada envia `Last-Event-ID` como cabeçalho.
5. **Transporte `websocket` adiado.** A interface do transporte fica no núcleo e no cliente, mas só o SSE é implementado. Com `stream.transport = websocket`, a aplicação não sobe (`stream.transport.unavailable`) até haver uso que justifique.
6. **Limites.** `stream.max-subscriptions` conta, por tenant, os datasets `stream` com espectadores; acima dele, o canal novo é recusado com 429 (`stream.limit.subscriptions`). `stream.max-messages-per-second` vale por dataset e tenant: no modo `replace`, fica só a mais recente, entregue na próxima vaga; no `append`, o excesso é descartado. Nos dois casos o evento seguinte leva `sampled: true`, e o widget mostra o indicador de amostragem.
7. **Conectores.** WebSocket no núcleo e MQTT no módulo `archboard-mqtt` (ADR-025).

## Resultado do spike de 200 espectadores (02/12/2026)

Tarefa 3.9 do pacote `add-http-and-stream-datasets`. O teste fica no repositório (`examples/archboard-exemplo`, `TelaoMqttTest.duzentosEspectadores`) e roda no CI: a aplicação de exemplo com servidor web de verdade (Tomcat até 04/12/2026; Jetty desde o ADR-030), PostgreSQL 15 e HiveMQ CE 2025.5 em contêiner; 200 clientes SSE (o `HttpClient` do JDK, na mesma máquina) no canal do telão; 20 mensagens MQTT, uma a cada 150 ms, dentro do limite padrão de 10 por segundo.

- **Entrega completa:** 4000 de 4000 eventos, com uma única assinatura no broker. [confirmado]
- **Latência do broker ao cliente:** p50 de 7 ms, p95 de 13 ms e máximo de 19 ms. [confirmado, numa máquina de desenvolvimento Apple Silicon; o CI do GitHub tende a ser mais lento]
- **Abertura dos 200 canais:** 422 ms. Memória usada pelo processo de teste inteiro (servidor e clientes): 120 MB; 261 threads ativas, contando as dos clientes. [confirmado]
- **O SSE assíncrono não prende thread do servidor web por espectador**: o envio sai da thread do conector, e o batimento, de um agendador com duas threads. [inferência, pela implementação com `SseEmitter`]
- **Com o Jetty (ADR-030, medido em 05/12/2026):**
  - Entrega completa: 4000 de 4000. Latência: p50 de 17 ms, p95 de 71 ms e máximo de 89 ms. [confirmado, na mesma máquina]
  - O Jetty usa a fila de aceitação padrão da JVM (50) e recusa com "connection reset" parte das 200 conexões abertas no mesmo instante. [confirmado: 113 recusas sem nova tentativa]
  - O espectador do teste passou a tentar de novo após 100 ms, como o widget, que reconecta sozinho. Com isso a abertura dos 200 levou 2,7 s, com 263 novas tentativas. [confirmado]
  - A rajada só acontece quando muitos telões reconectam juntos, por exemplo depois de reiniciar o servidor.
- **Espectador lento atrasa os outros da mesma assinatura**, porque o envio a cada espectador é síncrono. Com 200 clientes locais isso não apareceu. Se aparecer com redes ruins, a saída é uma fila por espectador. [inferência]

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
