# examples/

## archboard-exemplo

Um hospedeiro Spring Boot que embarca o ArchBoard pelo `archboard-spring-boot-starter` (RFC-001, seção 6; tarefa 7.5 do `add-core-foundation`). Serve o painel fixo "Vendas do mês" pela API, para dois tenants, com cada vendedor vendo só a própria carteira.

O que o hospedeiro fornece, e o que um produto de verdade trocaria:

| Peça | No exemplo | Num produto |
| --- | --- | --- |
| `ScopeResolver` | `TokensFixosScopeResolver`: tokens fixos no código, **só para o exemplo** | A identidade do produto; com Archbase, o módulo `archboard-archbase` |
| `ConnectionRegistry` | `ErpConnectionRegistry`: o `DataSource` do próprio ERP, sem pool do ArchBoard | Idem, ou as conexões cadastradas em `/connections` |
| `DatasetProvider` | `MetasPorSupervisorProvider`: metas em memória, por tenant | Um adaptador de ERP |
| Dados | `exemplo/erp.sql`, derivado de `prototype/fixtures.json` | O ERP do cliente, lido por usuário só de leitura |

Na subida, `CargaInicial` cria o schema `erp` de demonstração, grava os datasets da plataforma e publica o painel nos tenants `aurora` e `boreal`, no slot `home`.

### Links de exibição de telão (ADR-024)

`GET {api-path}/display/release` e `POST {api-path}/display/data` não passam pelo `ScopeResolver`: autenticam só pelo cabeçalho `Authorization: Display <token>`, com o escopo fixo gravado no link. Um hospedeiro com filtro de segurança próprio (Spring Security, por exemplo) precisa deixar passar `{api-path}/display/**` sem sessão; o ArchBoard recusa com 401 o que vier sem token válido. A loja padrão é a tabela `display_link` (migração `V4`). Um hospedeiro que fornece as próprias lojas e não fornece `DisplayLinkStore` fica com a funcionalidade desligada (`display.link.unavailable`, 501), sem afetar o resto.

### Telão com tempo real por MQTT (ADR-011, ADR-025)

Com `exemplo.mqtt.url` (por exemplo `tcp://localhost:1883`), a carga cria, nos dois tenants, a conexão MQTT `fabrica`, o dataset de tempo real `pedidos.ao-vivo` (tópico `archboard/exemplo/pedidos`) e o telão "Pedidos hoje", publicado no slot `telao`. As mensagens trazem o tenant no campo `tenant`: `{"tenant": "aurora", "total": 3415, "ts": 1733150000}`. O navegador só abre o canal `GET {api-path}/streams/pedidos.ao-vivo`; o endereço do broker fica no servidor. Broker na máquina local é endereço privado: rode com `archboard.security.block-private-hosts=false` só nesse caso.

O teste `TelaoMqttTest` sobe o exemplo com PostgreSQL e HiveMQ CE em contêiner, confere o contador e mede 200 espectadores no mesmo canal (resultado no ADR-011).

### Envio agendado (ADR-031)

O exemplo traz as interfaces do hospedeiro: `GruposDoExemplo` (grupos `carteira-v1`, `carteira-v2` e `gestao`), `TokensFixosScopeResolver` (o escopo de cada usuário é o mesmo do token dele) e `CanalEmPasta`, que grava, para cada destinatário, o arquivo em `<pasta>/<tenant>/<usuário>/` com o link ao lado (`exemplo.envios.pasta`, padrão `target/envios`). O desenho é o do módulo `archboard-render`, que precisa de um Chromium instalado.

A rota de desenho é a `desenho.html` da aplicação web (`web/archboard-web`), que lê o endereço da API do `/config.json` servido pelo exemplo. Para experimentar, rode a aplicação web com `npm run dev` (ela encaminha `/api` e `/config.json` para a porta 8080) e suba o exemplo com:

```sh
mvn -f examples/archboard-exemplo/pom.xml spring-boot:run -Dspring-boot.run.arguments="\
  --archboard.schedule.available=true --archboard.schedule.poll-interval=10s \
  --archboard.render.chromium-path=/usr/bin/chromium --archboard.render.page-url=http://localhost:5173/desenho.html \
  --archboard.tenant-defaults.schedule.enabled=true \
  --archboard.tenant-defaults.schedule.open-url=http://localhost:5173/#/publicacao/{dashboardId}"
```

No macOS, o Chromium é `/Applications/Google Chrome.app/Contents/MacOS/Google Chrome`. Só a página de desenho da aplicação web dispensa login; a agenda é criada pela API, com o token `aurora-gestor`:

```sh
curl -s -H 'Authorization: Bearer aurora-gestor' localhost:8080/api/archboard/v1/schedules/options
curl -s -H 'Authorization: Bearer aurora-gestor' -H 'Content-Type: application/json' localhost:8080/api/archboard/v1/schedules \
  -d '{"dashboardId": "<id>", "frequency": "daily", "time": "07:00", "format": "png",
       "groups": ["carteira-v1", "carteira-v2"], "channel": "pasta"}'
```

No horário, a Ana (`carteira-v1`) recebe em `target/envios/aurora/ana/` só a carteira v1, e o Bruno (`carteira-v2`), em `target/envios/aurora/bruno/`, só a v2. O histórico fica em `GET /schedules/{id}/deliveries`.

### Rodar

Precisa de PostgreSQL 15+ e do ArchBoard instalado no repositório Maven local:

```sh
mvn -f java/pom.xml install -DskipTests
EXEMPLO_DB_URL=jdbc:postgresql://localhost:5432/archboard EXEMPLO_DB_USER=archboard EXEMPLO_DB_PASSWORD=archboard \
  mvn -f examples/archboard-exemplo/pom.xml spring-boot:run
```

Tokens: `aurora-gestor`, `aurora-ana` (vendedora v1), `aurora-bruno` (v2), `aurora-estagiario` (sem carteira), `boreal-gestor`, `boreal-zeca`.

```sh
curl -s -H 'Authorization: Bearer aurora-ana' 'localhost:8080/api/archboard/v1/releases?slot=home'
curl -s -H 'Authorization: Bearer aurora-ana' -H 'Content-Type: application/json' localhost:8080/api/archboard/v1/data \
  -d '{"releaseId": "<id>", "widgetId": "w7", "dataset": "vendas.por-vendedor",
       "params": {"periodo": {"inicio": "2026-11-01", "fim": "2026-11-30"}}}'
```

### Propriedades com o prefixo `archboard.`

Tudo o que chega ao Spring com o prefixo `archboard.` é lido pelo catálogo de parâmetros, e chave fora do catálogo impede a aplicação de subir (RFC-005, regra 1). Isso inclui propriedade de sistema: o Surefire repassa `-Dalguma.coisa` do Maven para a JVM dos testes. Por isso a versão do ArchBoard no pom do exemplo se chama `archboardVersion`, e não `archboard.version`. Um hospedeiro deve seguir a mesma regra.

### Testes

`mvn -f examples/archboard-exemplo/pom.xml verify` sobe a aplicação com PostgreSQL em contêiner (Testcontainers; precisa de Docker) e confere, pela API: ranking e famílias com os valores do protótipo, carteira por vendedor, dois tenants sem cruzamento, recusas, e as suítes de contrato do `ScopeResolver` e do `DatasetProvider` do exemplo.

`EnvioAgendadoPontaAPontaTest` é o aceite do envio agendado (ADR-031), com o Chromium de verdade abrindo a `desenho.html` da aplicação web:
- uma agenda diária às 07:00 no fuso `America/Manaus` não sai às 10:59 UTC e sai às 11:00 UTC, para os grupos `carteira-v1` e `carteira-v2`;
- a Ana e o Bruno recebem cada um a sua imagem, e cada desenho lê só a própria carteira;
- num canal que falha, o histórico guarda as duas tentativas com `schedule.channel.failed`, e não há terceira.

Ele precisa do Chromium (`ARCHBOARD_CHROMIUM`, ou o Chrome do macOS) e da aplicação web construída (`npm run build` em `web/archboard-react` e depois em `web/archboard-web`). Sem eles, o teste falha.
