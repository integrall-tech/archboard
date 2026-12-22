# archboard-web

Aplicação web do modo serviço do ArchBoard (ADR-027). Não é publicada: o build vai na imagem do `archboard-server`.

Usa só o que `@archbase/archboard-react` exporta, pelo `dist` do pacote, como um hospedeiro. Login por OIDC com PKCE (`oidc-client-ts`); o provedor e o cliente vêm de `GET /config.json` do servidor (`archboard.server.oidc.issuer` e `archboard.server.oidc.client-id`).

## Desenvolvimento

```sh
npm --prefix ../archboard-react ci && npm --prefix ../archboard-react run build
npm ci
npm run dev        # proxy de /api e /config.json para http://localhost:8080
npm test && npm run typecheck && npm run build
```

O servidor serve o `dist` por `ARCHBOARD_WEB_DIR`. O telão por link fica em `telao.html#t=<token>`, sem login. A página de desenho do envio agendado fica em `desenho.html#ticket=<tíquete>`, aberta só pelo Chromium do servidor (ADR-031).
