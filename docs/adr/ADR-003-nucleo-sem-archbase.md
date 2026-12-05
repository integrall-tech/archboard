# ADR-003 — Núcleo sem Archbase, com módulo adaptador

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

Os produtos da casa usam o Archbase. A biblioteca de dashboards, porém, deve poder entrar em projetos que não o usam.

## Decisão

- `archboard-core` depende só do JDK 17 e de uma biblioteca de JSON (Jackson, ver ADR-016).
- `archboard-jpa` e `archboard-rest` dependem de JPA e Spring MVC, sem Archbase.
- `archboard-archbase` é um módulo à parte com as implementações de `ScopeResolver`, `PermissionEvaluator` e `AuditSink` sobre o Archbase.

### Revisão de 29/11/2026: o que o adaptador faz com o Archbase 3.4.4

Conferido nos jars do Archbase 3.4.4, a versão do VendaX [confirmado]:

| Interface | No adaptador |
| --- | --- |
| `ScopeResolver` | Tenant e usuário do usuário autenticado (`UserEntity.getTenantId()` e `getId()`), não do `ArchbaseTenantContext`, que é preenchido pelo cabeçalho `X-TENANT-ID`. Se o contexto estiver preenchido e divergir do usuário, a requisição é recusada (`scope.tenant-mismatch`, 403). Papéis pelo `ArchbaseRoleResolver` do hospedeiro; sem ele, nenhum papel. Atributos de escopo pelo ponto de extensão `ArchbaseScopeAttributes`, que o hospedeiro implementa. |
| `PermissionEvaluator` | Modelo de permissões do Archbase (`ArchbaseSecurityService.hasPermission`): a ação do ArchBoard vira a ação do Archbase sobre o recurso `ARCHBOARD_<TIPO>` (`ARCHBOARD_DASHBOARD`, `ARCHBOARD_RELEASE`, `ARCHBOARD_DATASET`, `ARCHBOARD_CONNECTION`, `ARCHBOARD_SETTINGS`, `ARCHBOARD_PLATFORM`). |
| `AuditSink` | Fica o padrão em tabela. O Archbase 3.4.4 não tem auditoria genérica: a trilha de segurança dele aceita só login, falha de login, logout, acesso negado e simulação [confirmado]. O adaptador envia as recusas de permissão do ArchBoard para `ArchbaseSecurityEventLogger.acessoNegado`, por um `AccessDeniedListener` do núcleo, para que apareçam na trilha de segurança do Archbase. |

O Archbase entra como dependência `provided`: o hospedeiro já o tem, e o ArchBoard não impõe versão nem dependências transitivas. O módulo compila em Java 25, exigência do Archbase 3.x; os demais seguem em Java 17.

> **Nota de 05/12/2026 (ADR-030):** o adaptador passa a compilar contra o Archbase 4.1.1, a linha para a qual o VendaX-ERP migra, também em Java 25. Os tipos usados e a auditoria descritos nesta revisão têm a mesma assinatura no 4.1.1. [confirmado pela compilação e pelos testes do módulo, 05/12/2026]

Uma regra de build (ArchUnit ou equivalente) falha a compilação se `core`, `jpa` ou `rest` importarem pacotes do Archbase.

## Consequências

- A lib serve a projetos Archbase e não Archbase.
- O que o Archbase já daria pronto no núcleo (tenant, auditoria, paginação) é reescrito de forma mínima ou exposto por interface.
- O frontend segue a mesma regra: `archboard-react` usa Mantine e não depende do Archbase React; um pacote adaptador pode existir depois.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Construir sobre o Archbase | Mais rápido, mas só embarca em projetos Archbase |
