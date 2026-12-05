---
title: Modo serviço
---

# Modo serviço

```mermaid
flowchart LR
  U[Usuário] -->|login OIDC + PKCE| IDP[Provedor OIDC]
  U -->|aplicação web| SRV[archboard-server]
  IDP -.->|JWKS| SRV
  SRV --> PG[(PostgreSQL)]
  SRV --> FD[(Fontes de dados)]
  PROD[Produto] -->|POST /embed/tokens| SRV
  PROD -->|iframe /embed| U
```

Imagem `ghcr.io/integrall-tech/archboard-server` (ADR-027): a API `/api/archboard/v1`, a aplicação web e as migrações do banco, para quem usa o ArchBoard sem embarcá-lo num produto Java. A identidade vem de um JWT de um provedor OIDC; o servidor não guarda senha nem sessão.

## O que é preciso

- **Postgres** 14 ou mais novo. O servidor cria e migra o schema `archboard` (`archboard.schema`) na subida e não toca nos outros.
- **Provedor OIDC** (Keycloak, Entra ID, Auth0, o do produto): um cliente **público** para a aplicação web, com PKCE e `redirect_uri` igual à raiz do servidor (`https://bi.exemplo.com/`). O token precisa trazer as claims `tenant`, `sub`, `roles` (lista) e, se houver escopo por atributo, `scope` (objeto) (RFC-001, seção 7).

## Variáveis de ambiente

Todo parâmetro do catálogo da RFC-005 vale como variável (`archboard.server.jwt.issuers` vira `ARCHBOARD_SERVER_JWT_ISSUERS`). As principais:

| Variável | Exemplo | Para quê |
| --- | --- | --- |
| `ARCHBOARD_DATASOURCE_URL` | `jdbc:postgresql://db:5432/archboard` | Banco do ArchBoard |
| `ARCHBOARD_DATASOURCE_USERNAME`, `ARCHBOARD_DATASOURCE_PASSWORD` | `archboard`, — | Usuário do banco (segredo) |
| `ARCHBOARD_SERVER_JWT_ISSUERS` | `https://login.exemplo.com/realms/integrall` | Emissores aceitos, separados por vírgula; as chaves vêm do JWKS da descoberta OIDC |
| `ARCHBOARD_SERVER_JWT_AUDIENCE` | `archboard` | Público que o token precisa trazer (opcional) |
| `ARCHBOARD_SERVER_OIDC_ISSUER` | `https://login.exemplo.com/realms/integrall` | Provedor do login da aplicação web |
| `ARCHBOARD_SERVER_OIDC_CLIENT_ID` | `archboard-web` | Cliente público da aplicação web |
| `ARCHBOARD_SECRETS_MASTER_KEY` | — | Chave que cifra as senhas das conexões (segredo; sem ela, não há conexões com senha) |
| `ARCHBOARD_EMBED_SIGNING_KEY` | — | Chave que assina os tokens de incorporação, 32 bytes ou mais (segredo; sem ela, não há incorporação) |
| `ARCHBOARD_EMBED_TOKEN_TTL` | `10m` | Validade do token de incorporação |
| `ARCHBOARD_ASSISTANT_API_KEY` | — | Chave da instalação para o assistente de IA (opcional; o tenant pode usar a própria, ADR-026) |
| `PORT` | `8080` | Porta HTTP |

Segredos vêm do orquestrador (secret do Kubernetes, `docker secret`, cofre), nunca da imagem.

## Exemplo com Docker Compose

```yaml
services:
  db:
    image: postgres:17-alpine
    environment:
      POSTGRES_DB: archboard
      POSTGRES_USER: archboard
      POSTGRES_PASSWORD: ${ARCHBOARD_DB_PASSWORD}
    volumes: [archboard-db:/var/lib/postgresql/data]
  archboard:
    image: ghcr.io/integrall-tech/archboard-server:0.7.0
    depends_on: [db]
    ports: ["8080:8080"]
    environment:
      ARCHBOARD_DATASOURCE_URL: jdbc:postgresql://db:5432/archboard
      ARCHBOARD_DATASOURCE_USERNAME: archboard
      ARCHBOARD_DATASOURCE_PASSWORD: ${ARCHBOARD_DB_PASSWORD}
      ARCHBOARD_SERVER_JWT_ISSUERS: https://login.exemplo.com/realms/integrall
      ARCHBOARD_SERVER_OIDC_ISSUER: https://login.exemplo.com/realms/integrall
      ARCHBOARD_SERVER_OIDC_CLIENT_ID: archboard-web
      ARCHBOARD_SECRETS_MASTER_KEY: ${ARCHBOARD_MASTER_KEY}
volumes:
  archboard-db:
```

## Saúde e operação

- `GET /actuator/health` responde `{"status":"UP"}` com o banco disponível; `/actuator/health/liveness` e `/actuator/health/readiness` servem aos probes do Kubernetes. Nenhum outro endpoint do Actuator é exposto.
- A imagem tem `HEALTHCHECK` próprio, roda com usuário sem privilégios (`archboard`) e não grava nada no disco: os dados ficam no Postgres.
- Atrás de um proxy reverso com TLS: o servidor não termina TLS. Encaminhe `X-Forwarded-Proto` e `X-Forwarded-Host`.
- Telão por link: `https://bi.exemplo.com/telao.html#t=<token>`, sem login (ADR-024).

## Incorporação por iframe

Detalhes em [Incorporação por iframe](./incorporacao-por-iframe.md).


Para um produto que não é Java mostrar um painel (ADR-027, item 5):

1. O administrador do tenant cadastra as origens do produto em **Parâmetros → `embed.allowed-origins`** (por exemplo, `https://vendax.exemplo.com`). Sem origem, a página não abre em iframe.
2. O **back-end do produto** troca o JWT do usuário por um token curto:

   ```http
   POST /api/archboard/v1/embed/tokens
   Authorization: Bearer <JWT do usuário>
   Content-Type: application/json

   {"releaseId": "..."}        ou        {"slot": "home.gestor"}
   ```

   A resposta traz `token`, `releaseId`, `expiresAt` e `url`.
3. O produto põe o endereço no iframe: `<iframe src="https://bi.exemplo.com{url}">`. O token vai no fragmento e não chega aos logs.

O token só abre a leitura daquela publicação e vence em `embed.token-ttl` (10 minutos por padrão): peça outro a cada abertura da tela.

## Montar a imagem localmente

```sh
mvn -f java/pom.xml -pl archboard-server -am package -DskipTests
(cd web/archboard-react && npm ci && npm run build)
(cd web/archboard-web && npm ci && npm run build)
cd java/archboard-server && sh scripts/montar-imagem.sh archboard-server:local
```

## Publicação

Por tag `server-v<versão>` na `main` (workflow `release-server.yml`): testes, licenças, build da aplicação web, a imagem verificada com um Postgres e, só então, `docker push` da versão e de `latest`. Um ensaio sem publicar sai pelo `workflow_dispatch` do mesmo workflow.
