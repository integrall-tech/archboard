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
