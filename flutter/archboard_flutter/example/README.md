# Exemplo do archboard_flutter

App Flutter que mostra um painel do ArchBoard com o `ArchBoardViewer`.

Sem configuração, abre um painel de **demonstração**: a publicação e os dados de uma empresa fictícia respondidos dentro
do app, sem servidor. Ele traz KPIs, o gráfico do mês, a meta, o ranking com filtro cruzado e o filtro de período. O
idioma e o tema são trocados na barra.

```sh
flutter run
```

Contra um servidor do ArchBoard (modo serviço ou embarcado):

```sh
flutter run --dart-define=ARCHBOARD_URL=https://servidor/api/v1/archboard \
            --dart-define=ARCHBOARD_TOKEN=<token> \
            --dart-define=ARCHBOARD_SLOT=<slot>          # ou ARCHBOARD_RELEASE=<publicação>
```

O token entra só na execução. Num app de verdade, ele vem do login do app (`token:` do `ArchBoardApi`), e a guarda do
cache fica numa pasta do `path_provider`, uma por usuário.
