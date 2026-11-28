# ADR-002 — Um núcleo, dois modos de entrega

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O editor precisa rodar como serviço Java independente e também embarcado como biblioteca dentro de outro projeto Java. Manter duas bases de código para isso não é sustentável.

## Decisão

Um único núcleo (`archboard-core`) concentra toda a regra. Dois empacotamentos finos ficam por cima:

- `archboard-spring-boot-starter`: modo embarcado, sobe por autoconfiguração dentro do produto hospedeiro.
- `archboard-server`: modo serviço, aplicação Spring Boot que usa o mesmo starter.

Tudo o que difere entre os modos fica atrás de interfaces de extensão definidas no núcleo: `ScopeResolver`, `PermissionEvaluator`, `DatasetProvider`, `ConnectionRegistry`, `DashboardStore`, `CacheStore`, `AssetStore`, `DesignAssistant`, `AuditSink`.

A API HTTP é a mesma nos dois modos e é versionada em `/api/archboard/v1`.

## Consequências

- Uma regra de segurança corrigida no núcleo vale para os dois modos.
- O starter e o servidor não podem conter regra de negócio; revisão de código deve barrar isso.
- O núcleo precisa de testes de contrato para cada interface, executados contra as implementações padrão e as do adaptador.
- O modo embarcado ganha datasets em processo (bean Java), que o modo serviço não tem.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Só serviço, consumido por HTTP | Perde datasets em processo e duplica identidade e escopo |
| Só biblioteca | Produtos que não são Java ficam de fora |
