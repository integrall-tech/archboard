# ADR-007 — Dados sempre por dataset no servidor

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

No DataVisool, o navegador envia o SQL em Base64 e o servidor só confere se o texto começa com `select`. [confirmado] Num produto multi-tenant isso permite ler dados de outro tenant.

## Decisão

1. O navegador nunca envia SQL, URL, cabeçalho ou credencial. Ele chama `POST /api/archboard/v1/data` com a chave do dataset e parâmetros.
2. O painel guarda só a chave do dataset e o mapeamento de parâmetros.
3. O núcleo valida os parâmetros contra o esquema do dataset, resolve o escopo pelo `ScopeResolver` e injeta os parâmetros reservados (`:tenantId`, `:userId`, `:scope.*`). Parâmetro reservado enviado pelo cliente é rejeitado com erro 400.
4. Dataset `sql` roda em transação somente leitura imposta pelo núcleo, com parâmetros por bind, limite de linhas e de tempo. Concatenação de texto em SQL não existe na definição.
5. Dataset sem regra de tenant declarada não pode ser publicado. Exceção: datasets da plataforma, que ficam em tabela própria e são gravados só por `PLATFORM_ADMIN`.
6. Em PostgreSQL, a conexão recebe `SET LOCAL app.tenant_id` e `app.user_id` para políticas de RLS do banco, como segunda barreira.
7. Criar ou alterar datasets `sql`, `http` e `stream` exige `PLATFORM_ADMIN` ou, quando `datasets.authoring` vale `tenant-admin`, o papel `DATASET_ADMIN` do tenant.
8. Toda execução gera registro de auditoria.
9. Escopo por atributo ausente recusa a execução, salvo papel de bypass declarado no dataset (RFC-002, seção 5.1).

## Consequências

- O autor de painéis depende de alguém para criar datasets novos. Isso é intencional na v1.
- O catálogo de datasets vira peça central e precisa de tela própria.
- Indicadores vindos de adapters de ERP entram como `provider`, sem passar por SQL.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| SQL no painel, validado no servidor | Validar SQL arbitrário com segurança é frágil |
| Confiar só no RLS do banco | Não cobre datasets `http` e `provider` |
