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
