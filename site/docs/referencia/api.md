---
title: API
---

# API

Todas as rotas ficam sob o prefixo `archboard.api-path` (padrão `/api/archboard/v1`), com o escopo resolvido no servidor. Erros vêm em `application/problem+json`, com um `code` estável e os valores como extensões; a mensagem vem no idioma de `Accept-Language` (pt-BR, en-US ou es).

No modo serviço, fora do prefixo: `GET /config.json` (prefixo da API e provedor OIDC, sem token), `GET /embed` (página de incorporação) e `GET /actuator/health`.

## Painéis, versões e publicações

| Método | Rota |
| --- | --- |
| `GET` | `/dashboards` |
| `POST` | `/dashboards` |
| `GET` | `/dashboards/{id}` |
| `PUT` | `/dashboards/{id}` |
| `DELETE` | `/dashboards/{id}` |
| `POST` | `/dashboards/{id}/duplicate` |
| `GET` | `/dashboards/{id}/versions` |
| `POST` | `/dashboards/{id}/versions` |
| `GET` | `/dashboards/{id}/versions/{number}` |
| `POST` | `/dashboards/{id}/versions/{number}/restore` |
| `GET` | `/dashboards/{id}/releases` |
| `POST` | `/dashboards/{id}/releases` |
| `POST` | `/dashboards/{id}/releases/{releaseId}/revert` |
| `GET` | `/dashboards/{id}/releases/{releaseId}/display-links` |
| `POST` | `/dashboards/{id}/releases/{releaseId}/display-links` |
| `DELETE` | `/dashboards/{id}/releases/{releaseId}/display-links/{linkId}` |

## Dados e tempo real

| Método | Rota |
| --- | --- |
| `POST` | `/data` |
| `GET` | `/datasets` |
| `GET` | `/datasets/{key}` |
| `PUT` | `/datasets/{key}` |
| `DELETE` | `/datasets/{key}` |
| `POST` | `/datasets/{key}/preview` |
| `GET` | `/datasets/{dataset}/preview-stream` |
| `POST` | `/datasets/{key}/cache/invalidate` |
| `GET` | `/streams/{dataset}` |

## Datasets da plataforma

| Método | Rota |
| --- | --- |
| `PUT` | `/platform/datasets/{key}` |

## Conexões

| Método | Rota |
| --- | --- |
| `GET` | `/connections` |
| `GET` | `/connections/{key}` |
| `PUT` | `/connections/{key}` |
| `DELETE` | `/connections/{key}` |

## Publicações para quem vê

| Método | Rota |
| --- | --- |
| `GET` | `/release-targets` |
| `GET` | `/releases` |
| `GET` | `/releases/{releaseId}` |

## Telão por link

| Método | Rota |
| --- | --- |
| `GET` | `/display/release` |
| `POST` | `/display/data` |
| `GET` | `/display/settings` |
| `GET` | `/display/streams/{dataset}` |
| `GET` | `/display/assets/{id}` |

## Parâmetros

| Método | Rota |
| --- | --- |
| `GET` | `/settings` |
| `GET` | `/settings/effective` |
| `GET` | `/settings/viewer` |
| `PUT` | `/settings/{key}` |

## Arquivos

| Método | Rota |
| --- | --- |
| `GET` | `/assets` |
| `POST` | `/assets` |
| `GET` | `/assets/{id}` |
| `GET` | `/assets/{id}/info` |
| `DELETE` | `/assets/{id}` |

## Templates

| Método | Rota |
| --- | --- |
| `GET` | `/templates` |
| `POST` | `/templates` |
| `GET` | `/templates/{id}` |
| `DELETE` | `/templates/{id}` |
| `POST` | `/templates/{id}/apply` |
| `GET` | `/templates/{id}/thumbnail` |

## Pacotes

| Método | Rota |
| --- | --- |
| `POST` | `/packages/export` |
| `POST` | `/packages/analyze` |
| `POST` | `/packages/import` |

## Assistente de IA

| Método | Rota |
| --- | --- |
| `GET` | `/assistant/sessions` |
| `POST` | `/assistant/sessions` |
| `POST` | `/assistant/sessions/{id}/messages` |
| `POST` | `/assistant/sessions/{id}/drafts/{draftId}/decision` |

## Escopo

| Método | Rota |
| --- | --- |
| `GET` | `/me` |

## Incorporação (só no modo serviço)

| Método | Rota |
| --- | --- |
| `POST` | `/embed/tokens` |

## Exemplo de erro

```json
{
  "type": "about:blank",
  "title": "Não autenticado",
  "status": 401,
  "code": "scope.unauthenticated",
  "detail": "Não foi possível identificar o usuário da requisição.",
  "instance": "/api/archboard/v1/dashboards"
}
```
