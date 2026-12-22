# RFC-001 — Arquitetura e modos de execução

- **Status:** Aceito
- **Data:** 2026-11-28
- **ADRs relacionados:** 001, 002, 003, 005

## 1. Resumo

O produto é um núcleo Java sem dependência de framework de produto, exposto por uma API única e empacotado de duas formas: biblioteca embarcada e serviço independente. O frontend é um pacote React usado nos dois modos.

## 2. Módulos

| Módulo | Conteúdo | Depende de |
| --- | --- | --- |
| `archboard-core` | Modelo do painel, migrações de formato, catálogo de datasets, execução com escopo, validação de patch, interpretador de expressões, pacotes, interfaces de extensão | JDK 17, biblioteca de JSON |
| `archboard-jpa` | Entidades, repositórios e migrações no schema `archboard` | core, JPA |
| `archboard-rest` | Controladores | core, Spring MVC |
| `archboard-archbase` | Adaptadores para o Archbase (ADR-003, revisão de 29/11/2026) | core, Archbase (`provided`); Java 25 |
| `archboard-spring-boot-starter` | Autoconfiguração do modo embarcado | core, jpa, rest |
| `archboard-render` | Implementação padrão do `DashboardRenderer` pelo Chromium sem tela, por CDP (ADR-031); opcional | core, JDK e Jackson |
| `archboard-server` | Aplicação do modo serviço | starter |
| `archboard-react` (npm) | Editor, visualizador, registro de widgets, cliente da API | React, Mantine, ECharts, TanStack Table (ADR-020) |
| `archboard_flutter` (Dart) | Visualizador nativo para os apps (ADR-014) | Flutter |

Regra de dependência: `core` não conhece nenhum outro módulo. `starter` e `server` não contêm regra de negócio.

## 3. Interfaces de extensão

```java
public interface ScopeResolver {
    Scope resolve(RequestContext request);
}

public record Scope(
    String tenantId,
    String userId,
    Set<String> roles,
    Map<String, Object> attributes   // ex.: "carteira" -> lista de clientes
) {}

public interface PermissionEvaluator {
    boolean can(Scope scope, Action action, ResourceRef resource);
}

public interface DatasetProvider {
    String key();                         // ex.: "vendas.total"
    DatasetContract contract();           // parâmetros e campos de saída
    DatasetResult execute(DatasetQuery query, Scope scope);
}

public interface ConnectionRegistry {
    Optional<ConnectionHandle> find(String tenantId, String connectionKey);
}

public interface DashboardStore { /* painéis, versões, publicações */ }
public interface CacheStore     { /* get, put com TTL, invalidate por prefixo */ }
public interface AssetStore     { /* put, get, delete por tenant */ }
public interface DesignAssistant { /* ver RFC-004 */ }
public interface AuditSink      { void record(AuditEvent event); }
public interface SettingsProvider { /* parâmetros de tenant, ver RFC-005 */ }
public interface SecretCipher   { /* cifra de segredos de conexão, ver RFC-005 */ }
public interface AccessDeniedListener { void denied(String path, String action, String resourceType); }
public interface TargetDirectory { List<TargetOption> search(Scope scope, TargetKind kind, String query, int limit); } // opcional, ADR-023
public interface RecipientDirectory { /* grupos do tenant e membros de um grupo */ }        // opcional, ADR-031
public interface UserScopeResolver  { Scope resolve(String tenantId, String userId); }       // opcional, ADR-031
public interface DeliveryChannel    { /* chave, nome e entrega de um envio */ }              // opcional, ADR-031
public interface DashboardRenderer  { /* desenho de uma publicação com um escopo */ }        // opcional, ADR-031
```

`RecipientDirectory`, `UserScopeResolver`, `DeliveryChannel` e `DashboardRenderer` são opcionais: sem eles, o envio agendado fica indisponível no tenant (ADR-031).

`TargetDirectory` é opcional: fornece papéis, usuários e slots ao diálogo de publicação (ADR-023). Sem ele, o diálogo aceita valores digitados.

`AccessDeniedListener` é avisado de cada recusa de permissão da API; o adaptador do Archbase o usa para levar as recusas à trilha de segurança do Archbase (ADR-003).

Implementações padrão que acompanham o starter: `DashboardStore` por JPA, `CacheStore` em memória, `AssetStore` em disco, `PermissionEvaluator` por papéis, `AuditSink` em tabela.

`ScopeResolver` não tem implementação padrão no modo embarcado. Sem ela, a aplicação não sobe. Isso evita um produto rodar sem escopo por descuido.

## 4. Papéis padrão

| Papel | Pode |
| --- | --- |
| `DASH_VIEWER` | Ver publicações destinadas a ele |
| `DASH_AUTHOR` | Criar e editar painéis, usar datasets do catálogo, pedir publicação |
| `DASH_PUBLISHER` | Publicar, reverter, definir destino |
| `DATASET_ADMIN` | Criar e alterar datasets e conexões |
| `DASH_ADMIN` | Tudo acima, templates do tenant, pacotes, parâmetros do tenant |
| `PLATFORM_ADMIN` | Recursos da plataforma: datasets globais, templates de produto, datasets de qualquer tenant quando `datasets.authoring` vale `platform` |

O hospedeiro mapeia os próprios papéis para estes pelo `PermissionEvaluator`.

## 5. API

Base: `/api/archboard/v1`. Mesma nos dois modos.

| Recurso | Operações |
| --- | --- |
| `/dashboards` | Listar, criar, ler, salvar rascunho, excluir, duplicar |
| `/dashboards/{id}/versions` | Listar, ler, restaurar |
| `/dashboards/{id}/releases` | Publicar, listar, reverter, definir destino |
| `/release-targets` | Papéis, usuários e slots para o destino, pelo `TargetDirectory` (ADR-023) |
| `/releases/{id}` | Ler a publicação para exibição |
| `/data` | Chamada única de dados (RFC-002) |
| `/streams/{dataset}` | Canal SSE de tempo real |
| `/datasets` | Catálogo; criação e alteração só para `DATASET_ADMIN` |
| `/connections` | Conexões SQL, HTTP e de stream |
| `/widget-types` | Catálogo de tipos registrado pelo frontend, usado pela IA |
| `/templates` | Listar, aplicar, salvar como template |
| `/packages` | Exportar, analisar importação, importar |
| `/assistant/sessions` | Conversa com o agente de IA (RFC-004) |
| `/assets` | Imagens e fontes |
| `/schedules` | Agendas de envio, histórico (`/schedules/{id}/deliveries`) e opções (`/schedules/options`) (ADR-031) |
| `/settings` | Catálogo e valores de parâmetros (RFC-005); `/settings/effective`, valores efetivos para o editor (ADR-023) |

O rascunho do painel usa gravação otimista: `GET /dashboards/{id}` devolve `ETag`, e `PUT` com `If-Match` desatualizado responde 409 (`dashboard.conflict`) (ADR-023).

Erros seguem RFC 9457 (`application/problem+json`), com `code` estável e os valores da mensagem (o teto, a chave) como extensões, para o frontend traduzir. O texto vem de resource bundles do núcleo, escolhido por `Accept-Language`; sem o cabeçalho, vale `archboard.default-locale`.

## 6. Modo embarcado

1. Adicionar `archboard-spring-boot-starter` (e `archboard-archbase`, se for o caso).
2. Implementar `ScopeResolver`.
3. Registrar beans `DatasetProvider`.
4. Instalar `archboard-react` e montar os componentes:

```tsx
<ArchBoardProvider baseUrl="/api/archboard/v1" getToken={getToken}
                    theme={mantineTheme} locale="pt-BR" widgets={[...builtin, ...proprios]}>
  <DashboardEditor dashboardId={id} onExit={voltar} />
</ArchBoardProvider>

<DashboardViewer releaseId={id} variables={{ periodo: "2026-11" }} />
```

O `DashboardEditor` aceita o mesmo `variables`: os valores valem nos dados da edição e da pré-visualização e não são gravados no rascunho.

Os componentes não usam estado global. Duas instâncias na mesma página funcionam de forma independente.

Configuração (`application.yml`):

```yaml
archboard:
  schema: archboard
  api-path: /api/archboard/v1
  data:
    max-rows-ceiling: 50000
    timeout-ceiling: 60s
  tenant-defaults:
    data.max-rows: 5000
  assistant:
    available: true
```

## 7. Modo serviço

Uma imagem Docker com API, aplicação web e migrações. Identidade por JWT de emissor configurado, com as claims `tenant`, `sub`, `roles` e `scope`. Um produto que não é Java embute o visualizador pelo pacote React ou por iframe com token de curta duração. Detalhes no ADR-027: validação por JWKS dos emissores configurados, login OIDC com PKCE na aplicação web, imagem `ghcr.io/integrall-tech/archboard-server`, token de incorporação em `POST /embed/tokens` com `frame-ancestors` pelas origens do tenant.

## 8. Banco de dados

PostgreSQL 15 ou superior. Schema próprio `archboard` (configurável), com tabela de histórico de migração separada da do hospedeiro. Toda tabela de tenant tem `tenant_id` não nulo e índice começando por ele.

Tabelas de tenant: `dashboard`, `dashboard_version`, `dashboard_release`, `release_target`, `dataset`, `connection`, `template`, `asset`, `assistant_session`, `tenant_setting`, `audit_event`, `dashboard_schedule` e `dashboard_delivery` (ADR-031).

Tabelas da plataforma, sem `tenant_id` e gravadas só por `PLATFORM_ADMIN`: `platform_dataset` e `platform_template`.

## 9. Requisitos não funcionais

| Item | Meta (os limites são parâmetros da RFC-005) |
| --- | --- |
| Chamada de dados em cache | p95 abaixo de 150 ms |
| Abertura de painel com 20 widgets | Primeira pintura completa abaixo de 2 s em rede local |
| Idiomas | Configuráveis; padrão pt-BR, en-US, es; nenhum texto fixo no código |
| Acessibilidade | Navegação por teclado no editor e no visualizador; contraste AA |
| Observabilidade | Métricas Micrometer e traços OpenTelemetry por chamada de dados |
| LGPD | Nenhum dado de tenant sai da infraestrutura sem opção explícita |
