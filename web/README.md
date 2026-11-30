# web/

## `archboard-react`

Pacote npm `@archbase/archboard-react`: provider, cliente da API, visualizador e widgets (ADR-010, RFC-003). Começou no pacote `add-viewer-and-widgets`.

```bash
cd web/archboard-react
npm ci
npm run typecheck   # tipos, incluindo os do painel copiados de schema/generated/ts
npm test            # Vitest com happy-dom
npm run build       # dist/: index.js e declarações
npx playwright install chromium && npm run e2e   # páginas de e2e/ no Chromium
npm run licencas    # produção só MIT, Apache-2.0 e BSD; teste e build pelo ADR-017 e pelo ADR-018
```

Os tipos do painel vêm do esquema canônico (`schema/generated/ts`) e são copiados para `src/modelo/gerado` antes de cada comando. Essa cópia não vai para o repositório.

No hospedeiro, o `ArchBoardProvider` fica dentro do `MantineProvider`:

```tsx
<MantineProvider>
  <ArchBoardProvider baseUrl="/api/archboard/v1" getToken={() => auth.token()} locale="pt-BR">
    …
  </ArchBoardProvider>
</MantineProvider>
```

A aplicação web do modo serviço entra depois, também em `web/`.
