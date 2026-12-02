# RFC-002 — Dados e segurança

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 007, 011, 015, 016

## 1. Resumo

O navegador pede dados por chave de dataset. O núcleo valida, injeta o escopo e executa. Nenhum SQL, URL ou credencial trafega do cliente para o servidor.

## 2. Definição de dataset

```json
{
  "key": "vendas.por-vendedor",
  "name": "Vendas por vendedor",
  "type": "sql",
  "connection": "erp-leitura",
  "scope": { "tenant": "required", "user": "by-attribute", "attribute": "vendedorId", "bypassRoles": ["gestor-comercial"] },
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
6. Executar com limites; truncar no limite efetivo de linhas e marcar `truncated`. O limite efetivo de linhas e de tempo é o menor entre o do dataset e o do tenant.
7. Registrar auditoria.

## 5. Invariantes de segurança

1. Todo dataset declara `scope.tenant`. O valor `required` exige que a definição use `:tenantId`; o núcleo confere isso ao salvar.
2. Dataset `sql` só aceita uma instrução, iniciada por `select` ou `with`, conferida por analisador léxico próprio (ADR-016). Texto com `;` fora de literal é recusado.
3. Toda execução de dataset `sql` roda em transação somente leitura, imposta pelo núcleo. No cadastro de uma conexão PostgreSQL, o núcleo inspeciona os privilégios do usuário (CREATE no schema; INSERT, UPDATE e DELETE em tabelas) e recusa a conexão se houver escrita, conforme o parâmetro `data.require-readonly-user` (padrão ligado). O núcleo nunca cria objetos no banco de origem.
4. Dataset `http` só chama hosts da lista permitida do tenant. Endereços privados e de metadados de nuvem são bloqueados por padrão.
5. Segredos ficam cifrados em repouso e nunca voltam em resposta de API.
6. Um autor vê só os datasets do próprio tenant e os da plataforma. Datasets da plataforma ficam em tabela própria, sem tenant, gravada só por `PLATFORM_ADMIN`. A busca por chave olha o tenant e depois a plataforma; criar no tenant uma chave que já existe na plataforma é recusado.
7. Token de exibição de telão carrega um escopo fixo definido na publicação, é revogável e não permite edição. Formato, transporte e regras no ADR-024.

## 5.1 Escopo por atributo

- Dataset com `scope.user = by-attribute` exige o atributo no escopo do usuário. Sem o atributo, a execução é recusada com 403.
- Exceção: usuário com um papel listado em `scope.bypassRoles` do dataset. Só nesse caso o núcleo liga o parâmetro como nulo, e o SQL pode tratar o nulo como "todos".
- Atributo do tipo lista (uma carteira de clientes) é ligado como array em PostgreSQL, para uso com `= any(:scope.carteira)`. Em outros bancos, é expandido em lista `IN` até `archboard.data.max-list-size` elementos, e acima disso a execução é recusada. Lista vazia devolve zero linhas.
- As variáveis de sessão `app.tenant_id` e `app.user_id` só são definidas quando a conexão é PostgreSQL, detectado pelos metadados da conexão.

## 5.2 Quem cria datasets

Depende do parâmetro de tenant `datasets.authoring` (RFC-005): `platform`, em que só o papel `PLATFORM_ADMIN` cria, ou `tenant-admin`, em que o papel `DATASET_ADMIN` do tenant também cria, limitado a `datasets.allowed-types`. As invariantes da seção 5 valem nos dois casos.

## 6. Cache

- Chave por (tenant, dataset, parâmetros, escopo usado).
- TTL do dataset; quando o dataset não define, vale `data.default-cache-ttl` do tenant. O intervalo de atualização do painel nunca fica abaixo de `data.min-refresh`.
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
- Usuário sem o atributo de escopo recebe 403; com papel de bypass, vê todas as linhas do tenant.
- Tentativa de escrita dentro de um dataset `sql` falha pela transação somente leitura.
- Conexão PostgreSQL com privilégio de escrita é recusada no cadastro.
