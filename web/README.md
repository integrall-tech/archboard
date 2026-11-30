# web/

## `archboard-react`

Pacote npm `@archbase/archboard-react`: provider, cliente da API, visualizador e widgets (ADR-010, RFC-003). Começou no pacote `add-viewer-and-widgets`.

```bash
cd web/archboard-react
npm ci
npm run typecheck   # tipos, incluindo os do painel copiados de schema/generated/ts
npm test            # Vitest com happy-dom
npm run build       # dist/: index.js e declarações
npx playwright install chromium && npm run e2e   # páginas de e2e/ no Chromium (sem o teste visual)
npm run e2e:visual:docker   # teste visual na imagem Linux do Playwright, a mesma do CI
npm run licencas    # produção só MIT, Apache-2.0 e BSD; teste e build pelo ADR-017 e pelo ADR-018
npm run exemplo     # aplicação de exemplo: o painel da fase 1 com os dados falsos do protótipo
```

**Publicação.** O pacote sai no npm como `@archbase/archboard-react` pela tag `react-v<semver>` criada na `main` (`.github/workflows/release-react.yml`, ADR-019), com proveniência. A versão vem da tag. Antes da primeira tag, rodar o ensaio: `gh workflow run release-react.yml -f versao=0.1.0`, que confere o token no escopo `@archbase` e termina em `npm publish --dry-run`.

**Aplicação de exemplo.** `e2e/fase1/` é o painel fixo da fase 1 com os widgets do catálogo, servido por um servidor falso montado a partir de `prototype/fixtures.json`. `?tema=dark` ou `?tema=light` força o esquema. Os testes E2E do contrato de telas e de acessibilidade usam essa página.

**Teste visual.** As imagens de referência (`e2e/visual/__screenshots__`) são do Chromium da imagem `mcr.microsoft.com/playwright` na versão do `@playwright/test`. Para atualizá-las depois de mudar um widget: `npm run e2e:visual:docker -- --update-snapshots=all`, e conferir as imagens antes do commit. O script copia os arquivos para dentro do contêiner, sem montar pastas do host.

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
