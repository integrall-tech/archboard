# ADR-012 — Formato do painel e do pacote: versionamento e migrações

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O JSON do painel é lido pelo editor, pelo visualizador web, pelo núcleo Java e, depois, por um renderizador Flutter. Pacotes exportados circulam entre ambientes e versões.

## Decisão

1. O painel tem `schemaVersion` (inteiro). Cada widget tem `type` e `typeVersion` (inteiro).
2. O esquema canônico é um JSON Schema versionado em `archboard-core`. Dele são gerados os tipos TypeScript e as classes Java.
3. Toda mudança incompatível de formato vem com uma migração pura `vN → vN+1` no núcleo, com teste de ida usando painéis reais anonimizados.
4. O núcleo migra na leitura e grava sempre na versão atual. O visualizador recusa versão maior que a que conhece, com mensagem clara.
5. Campo desconhecido é preservado na gravação, para que versões mais novas não percam dados ao passar por uma mais antiga.
6. O pacote exportado é um ZIP com `manifest.json`:

```json
{
  "format": "archboard-package",
  "formatVersion": 1,
  "editorVersion": "1.0.0",
  "exportedAt": "2026-11-28T18:00:00Z",
  "dashboards": [ { "id": "uuid", "name": "Vendas do mês", "schemaVersion": 1 } ],
  "datasets": [ "vendas.total" ],
  "assets": [ "assets/logo.png" ]
}
```

7. O pacote não carrega credenciais, conexões nem dados.

## Consequências

- O renderizador Flutter futuro implementa o mesmo esquema, sem mudança de formato.
- Migrações são código permanente; não se apaga migração antiga.
- Widgets de terceiros versionam os próprios `props` e fornecem migração.

## Adendo de 04/12/2026 — Exportação e importação (add-templates-packages-server)

1. **Conteúdo exportado:**
   - o rascunho dos painéis escolhidos (`dashboards/<id>.json`);
   - as definições de dataset do tenant que eles usam (`datasets/<chave>.json`), sem segredo;
   - os arquivos do `AssetStore` que eles referenciam (`assets/...`).
   Ficam de fora publicações, versões, conexões, datasets da plataforma e de provider, e qualquer linha de dados.
2. **Importação sem estado no servidor.** `POST /packages/analyze` recebe o ZIP e devolve o relatório. `POST /packages/import` recebe o ZIP de novo, com a escolha por painel (`copy`, `replace` ou `skip`), e grava numa transação (ADR-028). Nada fica guardado entre as duas chamadas.
3. **Datasets do pacote.** São criados só se não existirem no tenant e se quem importa puder criar datasets (`datasets.authoring`); conexão referenciada que não existe aparece no relatório. Dataset que já existe não é sobrescrito.
4. **Leitura segura.** Recusa o pacote inteiro quando: passa de `packages.max-size`; tem mais de `packages.max-entries` entradas; descompactado passa de `packages.max-uncompressed-size`; alguma entrada passa de `packages.max-compression-ratio`; tem caminho absoluto, com `..` ou fora de `manifest.json`, `dashboards/`, `datasets/` e `assets/`; ou tem arquivo de tipo não permitido.
5. **Tipos de arquivo.** Imagens PNG, JPEG e WebP, e fontes WOFF2, WOFF e TTF, conferidos pelo conteúdo, e não só pela extensão. SVG não é aceito, porque pode carregar script.
6. **Permissões.** Exportar e importar exigem o papel de administrador do tenant (`DASH_ADMIN`), além de `packages.export-enabled` e `packages.import-enabled`.
