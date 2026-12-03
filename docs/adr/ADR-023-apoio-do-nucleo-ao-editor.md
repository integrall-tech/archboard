# ADR-023 — Apoio do núcleo ao editor

- **Status:** Aceito
- **Data:** 2026-11-30
- **Decisor:** Edson Martins

## Contexto

Ao ler o pacote `add-grid-designer` contra a API do núcleo (pacote `add-core-foundation`), faltaram quatro apoios [confirmado no código em 30/11/2026]:

- `GET /settings` só responde a `PLATFORM_ADMIN` e `DASH_ADMIN`; um autor não lê os parâmetros que o editor usa (passos de desfazer, salvamento automático, grade padrão, tipos liberados, exportação, intervalo mínimo).
- Nada fornece os papéis, usuários e slots que o diálogo de publicação oferece.
- O resumo da lista de painéis não traz o modo de layout nem o destino da publicação.
- `PUT /dashboards/{id}` grava sem conferir a versão lida: duas abas ou dois autores se sobrescrevem em silêncio.

## Decisão

1. **Parâmetros efetivos para o editor.** `GET /settings/effective` devolve `{ chave: valor }` com os valores efetivos (tenant, instalação ou catálogo) das chaves do grupo "Editor e layout" da RFC-005 e de `data.min-refresh`, `export.image.enabled`, `publish.self-publish`, `blueprint.enabled` e `assistant.enabled`. Responde a quem pode editar painéis. Só leitura, sem faixa nem origem, e nunca chaves secretas.
2. **Diretório de destinos.** Interface opcional de extensão `TargetDirectory` (RFC-001), implementada pelo hospedeiro:
   ```java
   public interface TargetDirectory {
       List<TargetOption> search(Scope scope, TargetKind kind, String query, int limit); // ROLE, USER, SLOT
   }
   public record TargetOption(String value, String label) {}
   ```
   `GET /release-targets?kind=role|user|slot&q=` a expõe a quem pode publicar. Sem implementação, a resposta é vazia e o diálogo aceita valores digitados.
3. **Resumo do painel.** O item de `GET /dashboards` passa a trazer `layoutMode` e `targets` da publicação ativa, além do que já traz. Adendo de 01/12/2026: traz também `activeReleaseNumber`, o número da publicação ativa (nulo se nunca publicado), para a lista mostrar "Publicado · v3" como o protótipo.
4. **Gravação otimista.** `GET /dashboards/{id}` devolve a revisão do rascunho no cabeçalho `ETag`. `PUT /dashboards/{id}` com `If-Match` só grava se a revisão for a mesma; senão responde 409 com `code` `dashboard.conflict`. Sem `If-Match`, grava como hoje, para não quebrar clientes. O editor sempre envia `If-Match`.

5. **Parâmetros efetivos para o visualizador** (adendo de 01/12/2026). `GET /settings/viewer` devolve `{ chave: valor }` com os valores efetivos de `export.image.enabled` e `mobile.offline-cache`, a quem pode ver painéis. Mesmas regras do item 1: só leitura, sem faixa nem origem, nunca chaves secretas. Motivo: a spec `designer` pede a ação de exportar também no visualizador, escondida quando o tenant desliga `export.image.enabled`, e quem só vê painéis não pode ler `/settings/effective`. [confirmado: `TenantSettings.effectiveForEditor` exige `EDIT`]

6. **Parâmetros do blueprint** (adendo de 03/12/2026, pacote `add-blueprint`). `GET /settings/effective` passa a trazer também `publish.slots`, `blueprint.navigate-routes`, `blueprint.max-expression-depth`, `blueprint.max-expression-ops` e `blueprint.max-list-size`: o editor oferece só as rotas e os slots do tenant como destino de `navigate` e `popup`, e valida as expressões ao digitar com os mesmos limites que o núcleo usa ao salvar. `GET /settings/viewer` passa a trazer `blueprint.enabled`, `blueprint.max-steps` e os três limites das expressões, que o visualizador usa ao executar o blueprint. Mesmas regras do item 1; nenhuma dessas chaves é secreta. [confirmado: `SettingsCatalog`]

## Consequências

- O editor funciona com papéis de autor, sem depender de administrador.
- O hospedeiro decide de onde vêm papéis, usuários e slots; no modo serviço, o `archboard-server` pode implementar o diretório a partir do emissor de tokens.
- Conflito de gravação vira um aviso no editor, com opção de recarregar, e as alterações locais ficam em memória.
- A suíte de contrato das interfaces de extensão ganha o `TargetDirectory`.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Abrir `GET /settings` a autores | Expõe faixas, origens e chaves que não são do editor |
| Listas de destinos pela propriedade do provider React | Não serve ao modo serviço nem a outros clientes da API |
| Valor do parâmetro na resposta da publicação (adendo) | Mistura configuração do tenant num documento imutável; cada chave nova muda a resposta |
| Propriedade do `DashboardViewer` para ligar a exportação (adendo) | Tira a decisão do parâmetro do tenant e a passa ao código do hospedeiro |
| Revisão numérica nova na tabela | O instante de alteração já identifica a versão do rascunho; evita migração |
