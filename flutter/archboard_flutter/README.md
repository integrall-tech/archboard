# archboard_flutter

Visualizador nativo de painéis do [ArchBoard](https://github.com/integrall-tech/archboard) para Flutter (ADR-014). Lê o
mesmo JSON do painel e consome a mesma API do visualizador web; o editor continua só na web.

Em construção no pacote `add-flutter-renderer`, em duas fases. A Fase A traz o cliente da API, os tipos do painel, os
idiomas (pt-BR, en-US, es), a grade, os indicadores, os gráficos principais, a tabela e o ranking, as variáveis e os
filtros, e o cache offline.

## Licença

Apache-2.0. As dependências estão em `THIRD_PARTY.md` na raiz do repositório.
