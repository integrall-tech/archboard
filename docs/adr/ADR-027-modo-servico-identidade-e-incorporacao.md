# ADR-027 — Modo serviço: identidade, login, imagem e incorporação

- **Status:** Aceito
- **Data:** 2026-12-04
- **Decisor:** Edson Martins

## Contexto

O ADR-005 decide que o `archboard-server` entrega API, aplicação web própria e migrações, com identidade por JWT de emissor configurado e sem senha de usuário. A RFC-001 (seção 7) fixa as claims `tenant`, `sub`, `roles` e `scope` e pede incorporação por iframe com token de curta duração. Faltava decidir como o JWT é validado, como a aplicação web obtém o token, como a imagem é publicada e como funciona a incorporação. [confirmado]

## Decisão

1. **Validação do JWT.** O `archboard-server` valida o token com o `spring-security-oauth2-resource-server` (Apache-2.0), com chaves públicas obtidas por JWKS. Os emissores aceitos (emissor, URL do JWKS, público) ficam na configuração da instalação (`server.jwt.issuers`). Emissor fora da lista, assinatura inválida ou token vencido respondem 401.
2. **Claims.** `tenant` (tenant), `sub` (usuário), `roles` (papéis) e `scope` (atributos de escopo, objeto) viram o `Scope` do núcleo pelo `ScopeResolver` do servidor. Os nomes das claims são os da RFC-001; claim ausente responde 401.
3. **Login na aplicação web.** OIDC com PKCE no navegador, contra o provedor configurado (`server.oidc.*`), com a biblioteca `oidc-client-ts` (Apache-2.0). O token vai no cabeçalho `Authorization` de cada chamada, como no modo embarcado. O servidor não guarda senha nem sessão.
4. **Imagem Docker.** Publicada como `ghcr.io/integrall-tech/archboard-server`, por tag `server-v*` (ADR-019), sobre a imagem `eclipse-temurin` com JRE. Verificação de saúde pelo `/actuator/health` do Spring Boot Actuator (Apache-2.0), só com a parte de saúde exposta. O runtime Java na imagem é exceção de plataforma no adendo ao ADR-017.
5. **Incorporação por iframe.**
   - O produto chamador troca o próprio JWT por um token de incorporação em `POST /embed/tokens`, para uma publicação ou um slot, com validade de `embed.token-ttl` (padrão 10 minutos).
   - O token é assinado pelo servidor com `embed.signing-key` (segredo da instalação) e carrega tenant, usuário, papéis, escopo e o alvo; não dá acesso a mais nada.
   - A página `/embed` do servidor abre o visualizador com esse token.
   - O cabeçalho `Content-Security-Policy: frame-ancestors` lista as origens de `embed.allowed-origins` do tenant; sem origem cadastrada, a página não abre em iframe.
6. **Telas de administração.** A aplicação web reaproveita as telas do pacote React (lista de painéis, designer, visualizador, datasets, conexões, parâmetros). "Usuários e papéis" é uma tela só de leitura com o que veio no token e os papéis reconhecidos, porque o servidor não cadastra usuários.
7. **Mesma API nos dois modos.** A suíte de testes de API roda contra a aplicação de exemplo embarcada e contra o `archboard-server`, com os mesmos testes.

## Consequências

- Um artefato novo: a imagem `ghcr.io/integrall-tech/archboard-server`, e o módulo Maven `archboard-server` (aplicação, não biblioteca: não vai ao Maven Central).
- Dependências novas no `archboard-server`: Spring Security OAuth2 Resource Server e Spring Boot Actuator (Apache-2.0, com a árvore conferida no `THIRD_PARTY.md`); no frontend da aplicação web, `oidc-client-ts` (Apache-2.0).
- O hospedeiro que não é Java incorpora pelo iframe sem conhecer a API; quem é Java continua no modo embarcado.
- `embed.signing-key` e as chaves dos emissores são segredos da instalação, configurados pelo operador.

## Adendo de 04/12/2026 — Detalhes da D.1

1. **Emissores e público.** `server.jwt.issuers` é a lista das URLs dos emissores, e o JWKS de cada um vem da descoberta OIDC (`/.well-known/openid-configuration`). O público aceito fica num parâmetro próprio, `server.jwt.audience`. O catálogo da RFC-005 não tem tipo para lista de objetos, e a descoberta evita configurar a URL do JWKS à mão.
2. **Biblioteca.** A validação usa o `spring-security-oauth2-jose` (Apache-2.0), da mesma família do `spring-security-oauth2-resource-server`, sem a cadeia de filtros do Spring Security: o escopo continua vindo do `ScopeResolver` do núcleo, como no modo embarcado.
3. **Claim `scope`.** Só um objeto vira atributos de escopo; o `scope` texto do OAuth (por exemplo, `openid profile`) é ignorado.
4. **Logging.** O servidor usa Log4j 2 (Apache-2.0) no lugar do Logback, que é EPL/LGPL e iria na imagem (ADR-017). O Tomcat entra pela exceção 4 do ADR-017 (adendo de 04/12/2026). *Alterado pelo ADR-030 em 05/12/2026: o servidor passa a ser o Jetty, e a exceção 4 foi revista no adendo de 05/12/2026 ao ADR-017.*

## Adendo de 04/12/2026 — Detalhes da D.2

1. **Aplicação web** em `web/archboard-web`: não é publicada e vai na imagem. Consome `@archbase/archboard-react` pelo `dist`, como um hospedeiro, e por isso só enxerga o que o pacote exporta. Os textos dela ficam em pacotes de idioma próprios (pt-BR, en-US, es), somados aos do pacote pela propriedade `messages` do provider.
2. **`GET /config.json`**, sem token: o prefixo da API e o provedor OIDC (`server.oidc.issuer`, `server.oidc.client-id`). Não leva segredo nem dado de tenant.
3. **Login:** código com PKCE, cliente público, sessão na aba (`sessionStorage`) e renovação silenciosa. A rota pedida (fragmento) volta depois do login, e o código sai da barra de endereço.
4. **Rotas por fragmento** (`#/paineis`, `#/editor/<id>`, `#/publicacao/<id>`, `#/templates`, `#/datasets`, `#/parametros`): o servidor só serve arquivos estáticos (`ARCHBOARD_WEB_DIR`), sem regra de reescrita.
5. **Telão por link** em `telao.html#t=<token>` (ADR-024), sem o login OIDC; é o endereço que o editor dá ao criar um link de exibição.

## Adendo de 04/12/2026 — Detalhes da D.3

1. **Usuários e papéis** (`UserRoles`, exportado pelo pacote React): só leitura, com o escopo de quem usa, como o servidor o resolveu (`GET /me`, nos dois modos, pela mesma API), os papéis do token que o ArchBoard não usa e os seis papéis reconhecidos com o que cada um permite.
2. **As outras telas de administração já existem no pacote** e entram no menu da aplicação: conexões (com as de modelo de IA) em "Datasets e conexões"; hosts permitidos (`http.allowed-hosts`), assistente de IA e limites em "Parâmetros".

## Adendo de 04/12/2026 — Detalhes da D.5 (aprovados pelo decisor)

1. **Emissão.** `POST /embed/tokens`, com o JWT do produto e `{"releaseId"}` ou `{"slot"}`. O servidor confere se o usuário pode ver a publicação; um slot vira a publicação concreta na emissão. O token é um JWT HS256 assinado com `embed.signing-key` (32 bytes ou mais; sem ela, `embed.unavailable`, 501), emissor `archboard-embed`, com o escopo do usuário (tenant, `sub`, papéis, atributos), a publicação alvo e validade de `embed.token-ttl`. A resposta traz o endereço da página: `/embed?tenant=<id>#t=<token>&r=<publicação>`.
2. **O que o token abre.** O `JwtScopeResolver` reconhece o emissor `archboard-embed` e só aceita o token em: `GET /releases/{alvo}`, `GET /settings/viewer`, `POST /data` com o `releaseId` do alvo (o corpo é relido por um filtro do servidor), `GET /streams/{dataset}?releaseId={alvo}` e `GET /assets/{id}` dos arquivos que um `image` do alvo referencia. Qualquer outra rota, ou outra publicação, é `embed.out-of-target` (403); um token de incorporação não emite outro. Token vencido, adulterado ou de outra chave é 401. Tudo fica no `archboard-server`; o núcleo não muda.
3. **Página.** `/embed?tenant=<id>` responde `embed.html` com `Content-Security-Policy: frame-ancestors <origens de embed.allowed-origins do tenant>`, ou `'none'` sem origem, e `Referrer-Policy: no-referrer`. O token fica no fragmento: não chega ao servidor nem aos logs, e a página o tira da barra de endereço. Todo o resto do servidor responde `frame-ancestors 'none'` e `X-Frame-Options: DENY`.
4. **Formato.** `embed.allowed-origins` só aceita origens `https://host[:porta]`, como `widgets.iframe-allowed-origins`.
5. **Alternativa descartada:** os links de exibição do telão (ADR-024), que exigem permissão de publicar e usam um escopo sintético sem papéis; a incorporação usa o escopo do próprio usuário.

