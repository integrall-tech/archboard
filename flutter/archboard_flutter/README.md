# archboard_flutter

Visualizador nativo de painéis do [ArchBoard](https://github.com/integrall-tech/archboard) para Flutter (ADR-014). Lê o
mesmo JSON do painel e consome a mesma API do visualizador web; o editor continua só na web.

Em construção no pacote `add-flutter-renderer`, em duas fases. A Fase A traz o cliente da API, os tipos do painel, os
idiomas (pt-BR, en-US, es), a grade, os indicadores, os gráficos principais, a tabela e o ranking, as variáveis e os
filtros, e o cache offline.

## Uso

```dart
final api = ArchBoardApi(
  baseUrl: 'https://erp.exemplo/api/v1/archboard',
  // O token é do app: o pacote pede outro quando a API responde 401 e repete a chamada uma vez.
  token: ({bool renovar = false}) => sessao.token(renovar: renovar),
  locale: 'pt-BR',
);

ArchBoardViewer(api: api, slot: 'vendax.comercial', idioma: 'pt-BR');
```

Widgets nativos: `kpi-card`, `counter`, `gauge` e `ring-progress`; os doze gráficos da v1 (`line`, `area`, `column`,
`bar`, `stacked`, `grouped`, `pie`, `donut`, `radar`, `scatter`, `funnel` e `combo`, com o `fl_chart`; o funil é
desenho próprio); `data-table` e `ranking`. O radar precisa de pelo menos três categorias.

Widgets do app entram pelo mesmo contrato, por `type`, e substituem os nativos de mesmo nome
(`widgets: [DefinicaoDeWidget(...)]`). Widget sem versão nativa segue o parâmetro `mobile.unsupported-widget` do
tenant: aviso no lugar dele (`notice`, o padrão) ou nada (`hide`).

## Licença

Apache-2.0. As dependências estão em `THIRD_PARTY.md` na raiz do repositório.
