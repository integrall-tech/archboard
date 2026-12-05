---
title: Incorporação por iframe
---

# Incorporação por iframe

Um produto que não é Java mostra um painel do ArchBoard dentro das próprias telas por um iframe. O token do iframe é **curto** (10 minutos por padrão) e só abre a leitura de **uma** publicação.

```mermaid
sequenceDiagram
  autonumber
  actor U as Usuário
  participant FP as Tela do produto
  participant BP as Back-end do produto
  participant S as archboard-server
  U->>FP: abre a tela com o painel
  FP->>BP: pede o painel
  BP->>S: POST /api/archboard/v1/embed/tokens<br/>Authorization: Bearer (JWT do usuário)<br/>{"releaseId"} ou {"slot"}
  S->>S: confere se o usuário vê a publicação
  S-->>BP: token, releaseId, expiresAt, url
  BP-->>FP: url
  FP->>S: iframe src = /embed?tenant=…#t=token&r=…
  S-->>FP: página, com frame-ancestors = origens do tenant
  FP->>S: dados da publicação, com o token curto
```

## Passo a passo

1. O administrador do tenant cadastra as origens do produto em **Parâmetros → `embed.allowed-origins`** (por exemplo, `https://vendax.exemplo.com`). Sem origem cadastrada, a página não abre em iframe.
2. A instalação tem a chave de assinatura `ARCHBOARD_EMBED_SIGNING_KEY` (32 bytes ou mais).
3. O **back-end** do produto pede o token com o JWT do usuário e devolve a `url` à tela.
4. A tela põe o iframe com `src` igual ao endereço do servidor seguido da `url`.

## O que o token abre

| Abre | Não abre |
| --- | --- |
| A publicação alvo e os parâmetros do visualizador | Outra publicação, mesmo que o usuário a veja com o próprio acesso |
| Os dados, o tempo real e as imagens dessa publicação | Rascunhos, datasets, parâmetros do tenant, `/me` |
| | Emitir outro token |

O token vai no fragmento do endereço: não chega ao servidor nem aos logs, e a página o tira da barra de endereço. Vencido, a API responde 401 e o visualizador mostra o aviso de acesso encerrado.
