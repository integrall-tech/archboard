## 1. Protótipo e contrato

- [x] 1.1 Protótipo: coluna "Detalhe" no histórico da gaveta de agendas (`schedule-history`), com fixture de um envio que falhou com `widget.needs-config`; fixtures iguais no `index.html` e em `prototype/fixtures.json`

## 2. Núcleo

- [x] 2.1 `RecipientDirectory.locale` com padrão vazio; escolha do idioma entre `locales` (código inteiro, depois a língua) e `default-locale`, com teste
- [x] 2.2 Agrupamento dos desenhos por escopo e idioma, `RenderRequest.locale` (com o construtor antigo) e `Delivery.locales` preenchido, com teste
- [x] 2.3 Código de detalhe: o `RenderException` leva o código da página, validado pelo formato dos códigos e com até 100 caracteres, e o histórico o grava em `detailCode`, com teste

## 3. Persistência e API

- [ ] 3.1 Migração JPA com `detail_code` em `dashboard_delivery` e o campo na entidade, com teste
- [ ] 3.2 `detailCode` em `/schedules/{id}/deliveries`; tíquete `Render` em `/display/assets/{id}` só para os arquivos da publicação dele, com teste

## 4. Desenho

- [ ] 4.1 `ChromiumRenderer`: `&locale=` no fragmento e `Emulation.setLocaleOverride`, com teste

## 5. React

- [ ] 5.1 `DashboardSnapshot` com o idioma do fragmento e imagens pelo tíquete (`getAssetContent` no esquema `Render`), com teste
- [ ] 5.2 Coluna "Detalhe" no histórico do `DashboardSchedules`, com os textos em pt-BR, en-US e es e com teste

## 6. Exemplo, documentação e aceite

- [ ] 6.1 Exemplo: `GruposDoExemplo` com idioma (a Ana em `pt-BR`, o Bruno em `es`); guia "Envio agendado" no site e README
- [ ] 6.2 Aceite de ponta a ponta com o Chromium:
  - a mesma agenda envia em `pt-BR` e em `es`, e cada pessoa recebe a mensagem e o painel no seu idioma;
  - um painel com widget `image` sai com a imagem;
  - um widget sem configuração deixa `widget.needs-config` no histórico.

## 7. Publicação

- [ ] 7.1 Java e `@archbase/archboard-react` 0.11.0 (tags `java-v0.11.0` e `react-v0.11.0`, com a confirmação do decisor)
