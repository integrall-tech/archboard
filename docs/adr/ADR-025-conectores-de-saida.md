# ADR-025 — Conectores de saída: HTTP, WebSocket e MQTT

- **Status:** Aceito
- **Data:** 2026-12-02
- **Decisor:** Edson Martins

## Contexto

O pacote `add-http-and-stream-datasets` traz datasets que chamam sistemas externos a partir do servidor: APIs HTTP, e WebSocket e MQTT para o tempo real (ADR-011). Hoje a conexão de dataset só conhece JDBC (`StoredConnection` com URL JDBC, usuário e senha cifrada). [confirmado]

Três restrições pesam:

- O `archboard-core` só depende do JDK 17 e do Jackson (ADR-003, ADR-016). O JDK traz cliente HTTP e WebSocket (`java.net.http`), mas não MQTT. [confirmado]
- Só entram dependências MIT, Apache-2.0 ou BSD, inclusive transitivas (ADR-010).
- Chamada de saída a partir do servidor abre caminho para SSRF: o servidor alcança a rede interna e os endereços de metadados de nuvem, que o navegador não alcança. [inferência]

## Decisão

1. **Interface no núcleo.** O núcleo define um conector de stream (assinar, receber mensagens, encerrar, reconectar). O conector WebSocket e o cliente HTTP ficam no núcleo, com `java.net.http`.
2. **MQTT em módulo opcional.** O conector MQTT fica no módulo `archboard-mqtt`, com o HiveMQ MQTT Client (Apache-2.0). O starter o registra quando o módulo está no classpath; sem ele, dataset `stream` de MQTT é recusado com `dataset.stream.protocol-unavailable`. Cada dependência transitiva é conferida e registrada no `THIRD_PARTY.md`.
3. **Conexão com tipo.** A conexão ganha `kind`: `jdbc`, `http`, `websocket` ou `mqtt`, com configuração própria por tipo e um segredo cifrado (migração `V5`):
   - `http`: URL base e um cabeçalho secreto (nome e valor, por exemplo `Authorization`);
   - `websocket`: URL e um cabeçalho secreto;
   - `mqtt`: endereço do broker (`tcp://` ou `ssl://`), usuário e senha.
   O dataset aponta para a conexão e guarda só caminho, método, tópico e mapeamento. A cifra e a regra de que o segredo nunca volta na API são as da fundação (`SecretCipher`, RFC-002, invariante 5).
4. **Uma política para toda saída.** HTTP, WebSocket e MQTT obedecem às mesmas regras:
   - o host precisa estar em `http.allowed-hosts` do tenant;
   - com `security.block-private-hosts` ligado (padrão), todo endereço resolvido do host precisa ser público: nada de loopback, faixas privadas, link-local (inclui `169.254.169.254`), CGNAT, multicast nem os equivalentes IPv6;
   - o DNS é resolvido ao gravar a conexão e de novo antes de cada conexão de saída.
   Broker em rede interna (instalação on-premises) exige desligar `security.block-private-hosts` na instalação.
5. **Sem redirecionamento.** O cliente HTTP não segue redirecionamento: resposta 3xx vira erro `dataset.http.redirect` para o widget.
6. **Só leitura, no que depende do ArchBoard.** Dataset `http` aceita só `GET` e `POST`; o `POST` existe para APIs de consulta. O ArchBoard não tem como saber se o `POST` de uma API externa grava algo; isso é responsabilidade de quem cadastra o dataset e fica dito na tela.
7. **Host fixo.** Variáveis (`{{param}}`, `{{tenantId}}`, `{{userId}}` e `{{scope.<atributo>}}`) entram no caminho, na query, nos cabeçalhos e no corpo, nunca no host: a URL base vem da conexão.

## Consequências

- O núcleo continua só com JDK e Jackson; quem não usa MQTT não leva o cliente MQTT nem as dependências dele.
- Um artefato publicado novo: `tech.integrall.archboard:archboard-mqtt`.
- Fica uma janela de DNS rebinding entre a conferência do endereço e a conexão: o `java.net.http` do JDK 17 não permite fixar o endereço resolvido. A lista de hosts permitidos, que o administrador do tenant mantém, reduz o risco. [inferência]
- A tabela `connection` ganha colunas; conexões existentes viram `kind = jdbc`.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Eclipse Paho | Licença dupla EPL-2.0/EDL-1.0, sem release desde 2020 |
| Cliente MQTT próprio no núcleo | Um protocolo inteiro para manter, com TLS e reconexão |
| MQTT dentro do `archboard-core` com biblioteca | Quebra a regra de dependências do núcleo (ADR-003) |
| Seguir redirecionamento só para host permitido | Mais código e mais casos a testar, para um uso raro em APIs de dados |
| Política só para HTTP | WebSocket é HTTP com upgrade, e um broker MQTT também é saída do servidor: as mesmas regras de SSRF valem |

## Adendo de 03/12/2026 — Conexão `llm`

O ADR-026 (adendo de 03/12/2026) acrescenta o tipo `llm`: URL base `https://` do provedor de modelo e a chave como segredo cifrado, enviada em `Authorization: Bearer`. A conexão segue a mesma política de saída do item 4 e serve só ao assistente; dataset que aponta para ela é recusado.
