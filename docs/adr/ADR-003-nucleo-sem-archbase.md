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

Uma regra de build (ArchUnit ou equivalente) falha a compilação se `core`, `jpa` ou `rest` importarem pacotes do Archbase.

## Consequências

- A lib serve a projetos Archbase e não Archbase.
- O que o Archbase já daria pronto no núcleo (tenant, auditoria, paginação) é reescrito de forma mínima ou exposto por interface.
- O frontend segue a mesma regra: `archboard-react` usa Mantine e não depende do Archbase React; um pacote adaptador pode existir depois.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Construir sobre o Archbase | Mais rápido, mas só embarca em projetos Archbase |
