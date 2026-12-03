# ADR-024 — Link de exibição de telão com token de escopo fixo

- **Status:** Aceito
- **Data:** 2026-12-01
- **Decisor:** Edson Martins

## Contexto

O pacote `add-free-canvas` pede links de exibição para telões: uma tela sem pessoa logada mostra uma publicação, com os dados escopados (RFC-004, seção 3; RFC-002, invariante 7). A spec `canvas-layout` exige escopo fixo, validade e revogação, sem permitir edição. Não havia definição técnica de como o token é gerado, guardado, transportado e aceito. [confirmado]

Hoje o escopo de toda requisição vem do `ScopeResolver` do hospedeiro, a partir da sessão do usuário (RFC-001, seção 3). Um telão não tem usuário.

## Decisão

1. **Token.** 256 bits aleatórios (`SecureRandom`), em base64url. É mostrado uma única vez, na criação. O banco guarda só o hash SHA-256; o token não aparece em log nem em auditoria.
2. **Transporte.** O link leva o token no fragmento da URL (`…#t=<token>`), que o navegador não envia ao servidor nem em `Referer`. O componente de exibição lê o fragmento, o retira da barra de endereço e manda o token no cabeçalho `Authorization: Display <token>`. O token nunca vai em parâmetro de consulta.
3. **Escopo fixo.** Escolhido por quem cria o link e gravado com ele:
   - o tenant da publicação;
   - atributos de escopo (`attributes`, os mesmos dos datasets, por exemplo `vendedorId`), escolhidos na criação;
   - usuário sintético `display:<id do link>`, sem papéis.
   O escopo do link não muda depois de criado; para outro escopo, cria-se outro link.
4. **O que o token permite.** Só ler a publicação a que o link está ligado e fazer as chamadas de dados dessa publicação, com as mesmas regras da chamada de dados (RFC-002, seção 4). Nada de rascunho, edição, catálogo, parâmetros, outras publicações ou outros tenants. O núcleo resolve o escopo do link sem passar pelo `ScopeResolver` do hospedeiro.
5. **Validade e revogação.** Validade escolhida na criação, de no máximo `display.token-max-days` (RFC-005). Revogar é imediato: a próxima chamada recusa com `display.link.revoked`; vencido, `display.link.expired`. A tela mostra o aviso de acesso encerrado. Reverter ou republicar o painel não muda o link: ele continua na publicação em que foi criado.
6. **Gestão.** Quem pode publicar o painel cria, lista e revoga os links da publicação: `POST /dashboards/{id}/releases/{rid}/display-links`, `GET` na mesma rota e `DELETE …/display-links/{linkId}`. A lista mostra nome, escopo, validade, criação, último uso e estado, nunca o token.
7. **Exibição.** `GET /display/release` e `POST /display/data`, autenticados só pelo cabeçalho `Authorization: Display`. O componente React `DashboardDisplay` faz a exibição; a rota pública que o carrega é do hospedeiro (no modo embarcado) ou da aplicação do modo serviço.
8. **Auditoria.** Criar, revogar e o primeiro uso de cada dia geram evento de auditoria com o id do link, sem o token.
9. **Armazenamento.** Interface `DisplayLinkStore` no núcleo; implementação JPA no `archboard-jpa`, com a tabela `display_link` (migração `V4`).

## Adendo de 02/12/2026 (pacote `add-http-and-stream-datasets`)

O item 4 passa a incluir o tempo real: `GET /display/streams/{dataset}?widgetId=…`, com `Authorization: Display`, abre o canal de um dataset `stream` usado por um widget da publicação do link, com o escopo fixo dele. As regras do canal são as do ADR-011 (adendo). Sem isso, um telão aberto pelo link não recebe dados de tempo real, que é o uso principal do telão.

## Consequências

- O telão funciona sem sessão de usuário e sem mudar a autenticação do hospedeiro.
- Vazar o link dá acesso de leitura a uma publicação, com um escopo, até a revogação ou o vencimento. Por isso o escopo é fixo e explícito, a validade tem teto do tenant e a revogação é imediata.
- O hospedeiro precisa servir uma rota pública com o `DashboardDisplay`; o ArchBoard não serve páginas no modo embarcado.
- O cabeçalho `Authorization: Display` precisa passar pelo filtro de segurança do hospedeiro só nas rotas `/display/*`; o starter documenta isso.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Token em parâmetro de consulta | Vai para logs de acesso, proxies e `Referer` |
| JWT assinado e sem estado | Não permite revogar antes do vencimento sem lista de bloqueio, que é estado de qualquer forma |
| Usuário de serviço do hospedeiro logado no telão | Exige sessão longa e credencial no aparelho; escopo depende do cadastro do hospedeiro |
| Escopo calculado a cada chamada pelo `ScopeResolver` | Não há usuário; o escopo do telão precisa ser explícito e estável |

## Adendo de 03/12/2026: parâmetros do visualizador no telão

O telão executa o blueprint do painel (pacote `add-blueprint`) e precisa dos mesmos parâmetros que o visualizador lê de `GET /settings/viewer`, que exige usuário. `GET /display/settings`, com `Authorization: Display <token>`, devolve esses valores efetivos para o tenant do link, com as mesmas regras: só leitura, sem faixa nem origem, nunca chaves secretas. Token inválido, revogado ou vencido recebe a mesma resposta das outras rotas de exibição.
