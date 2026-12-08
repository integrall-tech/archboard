# schema/

Fonte única dos formatos compartilhados por Java, TypeScript e Dart (ADR-013, ADR-016).

| Caminho | O que é |
| --- | --- |
| `painel/dashboard.v1.schema.json` | JSON Schema canônico do painel, `schemaVersion` 1 |
| `exemplos/` | Corpus do teste de concordância entre o validador do núcleo e o esquema |
| `generated/ts/` | Tipos TypeScript gerados. Não edite à mão |
| `gerar-tipos.mjs` | Gerador dos tipos TypeScript |
| `plataformas/flutter.json` | Tipos de widget com versão nativa no Flutter: o pacote React lê para declarar `platforms`, e o teste do Flutter confere contra o registro nativo |

## Gerar

```sh
cd schema
npm ci --ignore-scripts
npm run gerar       # regenera generated/ts
npm run licencas    # confere as licenças das ferramentas (ADR-018)
```

As classes Java são geradas no build do `archboard-core` pelo jsonschema2pojo e não entram no repositório. Os tipos TypeScript entram; o CI regenera e falha se houver diferença. O Dart segue o mesmo caminho no pacote `add-flutter-renderer`.

Mais tarde, aqui também ficam a gramática e a suíte de conformidade das expressões (ADR-008).
