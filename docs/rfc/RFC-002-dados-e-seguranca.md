# RFC-002 — Dados e segurança

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 007, 011

## 1. Resumo

O navegador pede dados por chave de dataset. O núcleo valida, injeta o escopo e executa. Nenhum SQL, URL ou credencial trafega do cliente para o servidor.

## 2. Definição de dataset

```json
{
  "key": "vendas.por-vendedor",
  "name": "Vendas por vendedor",
  "type": "sql",
  "connection": "erp-leitura",
  "scope": { "tenant": "required", "user": "by-attribute", "attribute": "vendedorId" },
  "params": [
    { "name": "periodo", "type": "dateRange", "required": true },
    { "name": "filial", "type": "string", "required": false }
  ],
  "definition": {
    "sql": "select v.nome as vendedor, sum(p.valor) as total from pedido p join vendedor v on v.id = p.vendedor_id where p.tenant_id = :tenantId and p.data between :periodo.inicio and :periodo.fim and (:filial is null or p.filial = :filial) and (:scope.vendedorId is null or p.vendedor_id = :scope.vendedorId) group by v.nome order by total desc"
  },
  "output": [
    { "field": "vendedor", "type": "string", "role": "dimension" },
    { "field": "total", "type": "number", "role": "measure", "unit": "BRL", "format": "currency" }
  ],
  "cache": { "ttlSeconds": 300 },
  "limits": { "maxRows": 500, "timeoutSeconds": 10 }
}
```

## 3. Tipos

| Tipo | `definition` | Execução |
| --- | --- | --- |
| `sql` | Texto SQL com parâmetros nomeados | JDBC somente leitura, bind de parâmetros |
| `http` | Método, URL com variáveis, cabeçalhos, corpo, `resultPath` (JSONPath), mapeamento de campos | Cliente HTTP do servidor, hosts permitidos |
| `provider` | Chave de um bean `DatasetProvider` | Em processo |
| `static` | Linhas em JSON | Leitura direta |
| `stream` | Protocolo, tópico, formato, modo `replace` ou `append` | Ponte no servidor (ADR-011) |

## 4. Chamada de dados

```
POST /api/archboard/v1/data
{
  "releaseId": "uuid",          // ou "dashboardId" em edição
  "widgetId": "w3",
  "dataset": "vendas.por-vendedor",
  "params": { "periodo": { "inicio": "2026-11-01", "fim": "2026-11-30" } }
}
```

Resposta:

```json
{
  "fields": [ { "field": "vendedor", "type": "string" }, { "field": "total", "type": "number", "unit": "BRL" } ],
  "rows": [ { "vendedor": "Ana Prado", "total": 184320.5 } ],
  "meta": { "cached": true, "generatedAt": "2026-11-28T18:02:11Z", "truncated": false }
}
```

Passos no núcleo, nesta ordem:

1. Resolver o `Scope` da requisição.
2. Conferir que o widget existe no painel ou publicação informada e que usa esse dataset. Um cliente não pode chamar um dataset que o painel não referencia.
3. Conferir permissão de ver o painel e de usar o dataset.
4. Validar `params` contra o esquema. Nome reservado (`tenantId`, `userId`, `scope.*`) no corpo causa erro 400.
5. Montar a chave de cache: tenant, dataset, parâmetros normalizados, parte do escopo que o dataset usa.
6. Executar com limites; truncar em `maxRows` e marcar `truncated`.
7. Registrar auditoria.

## 5. Invariantes de segurança

1. Todo dataset declara `scope.tenant`. O valor `required` exige que a definição use `:tenantId`; o núcleo confere isso ao salvar.
2. Dataset `sql` só aceita uma instrução, iniciada por `select` ou `with`, analisada por parser SQL. Texto com `;` fora de literal é recusado.
3. A conexão de dataset `sql` usa usuário de banco somente leitura. O núcleo recusa conexão cujo teste de escrita tenha sucesso.
4. Dataset `http` só chama hosts da lista permitida do tenant. Endereços privados e de metadados de nuvem são bloqueados por padrão.
5. Segredos ficam cifrados em repouso e nunca voltam em resposta de API.
6. Um autor vê só os datasets do próprio tenant e os globais.
7. Token de exibição de telão carrega um escopo fixo definido na publicação, é revogável e não permite edição.

## 5.1 Quem cria datasets

Depende do parâmetro de tenant `datasets.authoring` (RFC-005): `platform`, em que só a equipe da plataforma cria, ou `tenant-admin`, em que o papel `DATASET_ADMIN` do tenant também cria, limitado a `datasets.allowed-types`. As invariantes da seção 5 valem nos dois casos.

## 6. Cache

- Chave por (tenant, dataset, parâmetros, escopo usado).
- TTL do dataset; o painel pode pedir intervalo de atualização maior, nunca menor que o mínimo do dataset.
- Invalidação por prefixo de dataset, disponível ao `DATASET_ADMIN` e por API para o hospedeiro.
- Requisições iguais simultâneas compartilham uma execução.

## 7. Auditoria

Evento `data.query`: tenant, usuário, dataset, painel, widget, parâmetros, duração, linhas, cache sim ou não, resultado. Eventos de administração: criação e alteração de dataset e conexão, publicação, reversão, importação de pacote.

## 8. Tempo real

Ver ADR-011. O widget declara na definição se aceita `stream`. O visualizador abre um canal SSE por dataset, não por widget.

## 9. Testes obrigatórios

- Dois tenants com os mesmos painéis: nenhum dado cruza.
- Vendedor A não vê linhas do vendedor B no mesmo tenant.
- Parâmetro reservado no corpo é recusado.
- Chamada a dataset que o painel não referencia é recusada.
- Dataset `sql` com segunda instrução é recusado ao salvar.
- Dataset `http` apontando para endereço privado é recusado.
