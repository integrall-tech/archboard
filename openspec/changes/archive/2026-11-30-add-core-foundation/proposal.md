# Change: Fundação do núcleo

## Why

Dados e escopo por tenant são a parte que não se corrige depois. Antes de qualquer tela, o núcleo precisa guardar painéis, executar datasets com escopo e provar isolamento entre tenants e entre usuários.

## What Changes

- Cria os módulos `archboard-core`, `archboard-jpa`, `archboard-rest`, `archboard-spring-boot-starter` e `archboard-archbase`.
- Define o JSON Schema do painel (`schemaVersion` 1) e gera tipos Java e TypeScript.
- Define as interfaces de extensão e as implementações padrão.
- Implementa datasets `sql`, `provider` e `static`, e a chamada única de dados.
- Implementa persistência de painel, versão e publicação, sem interface de edição.
- Implementa auditoria e cache.
- Implementa o catálogo de parâmetros e a configuração em três níveis.

## Impact

- Specs novas: `dashboard-model`, `data-access`, `configuration`.
- Referências: ADR-002, ADR-003, ADR-007, ADR-012, ADR-013, ADR-015, ADR-016, ADR-017, ADR-018; RFC-001, RFC-002, RFC-005.
- Saída verificável: um painel fixo em JSON servido pela API com dados de dois tenants, cada vendedor vendo só a própria carteira.
