# Change: Idioma de quem recebe, imagens e código do erro no envio agendado

## Why

A implementação e o aceite do `add-scheduled-delivery` (versão 0.10.0) deixaram três lacunas, tratadas no adendo de 22/12/2026 ao ADR-031:

1. Nenhuma interface do hospedeiro informa o idioma de cada destinatário. O envio sai com `Delivery.locales` vazio, e o painel é desenhado no idioma do navegador do servidor. [confirmado]
2. O tíquete `Render` não vale em `/display/assets/{id}`, e por isso o widget `image` não aparece no painel enviado. [confirmado]
3. O histórico guarda só `render.widget-failed` quando um widget falha. O código que a página informou (por exemplo, `widget.needs-config`) se perde. [confirmado]

## What Changes

- **Idioma de quem recebe:**
  - `RecipientDirectory.locale(tenantId, userId)`, com implementação padrão que devolve vazio.
  - O idioma vale se estiver em `locales`, conferido pelo código inteiro e depois só pela língua; sem isso, vale `default-locale`.
  - O idioma entra no agrupamento dos desenhos, junto com o escopo, e vai em `Delivery.locales`.
- **Desenho no idioma:**
  - `RenderRequest` ganha o campo `locale`.
  - O `ChromiumRenderer` passa o idioma no fragmento (`&locale=`) e fixa o do navegador por `Emulation.setLocaleOverride`.
  - O `DashboardSnapshot` usa o idioma do fragmento.
- **Imagens:** o tíquete `Render` passa a valer em `/display/assets/{id}`, só para os arquivos referenciados pelos widgets `image` da publicação do tíquete.
- **Código do erro:**
  - coluna `detail_code` em `dashboard_delivery`, com o código que a página informou, validado pelo formato dos códigos do ArchBoard;
  - `detailCode` na rota `/schedules/{id}/deliveries`;
  - coluna "Detalhe" no histórico da gaveta. O `errorCode` não muda.

Fora deste pacote: o envio agendado no modo serviço (ADR-031, item 12).

## Impact

- Specs: `scheduled-delivery` (requisitos "Destinatários com o próprio escopo", "Tíquete de desenho", "Entrega pelo canal do hospedeiro", "Histórico sem conteúdo" e "Agendas na lista de painéis") e `viewer` ("Página de desenho").
- Código:
  - `archboard-core`, `archboard-jpa` (migração nova), `archboard-rest` e `archboard-render`;
  - `web/archboard-react`;
  - o protótipo (coluna "Detalhe" no histórico);
  - o exemplo (`GruposDoExemplo` com idioma).
- Compatibilidade:
  - as interfaces mudam só por acréscimo, e a `RenderRequest` mantém o construtor antigo;
  - nenhum parâmetro novo no catálogo;
  - sem `locale` no hospedeiro, vale `default-locale`, e não o idioma do navegador do servidor.
- Publicação: Java e `@archbase/archboard-react` 0.11.0, com a confirmação do decisor.
- Decisão: adendo de 22/12/2026 ao ADR-031.
