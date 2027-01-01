# archboard_flutter

Visualizador nativo de painéis do [ArchBoard](https://github.com/integrall-tech/archboard) para Flutter (ADR-014). Lê o
mesmo JSON do painel e consome a mesma API do visualizador web; o editor continua só na web.

Feito no pacote `add-flutter-renderer`, em duas fases: a Fase A e parte da Fase B saíram na 0.1.0; a 0.2.0 conclui a
Fase B, com o mapa coroplético e os testes de imagem, de comparação com o web, de aparelhos e sem conexão.

| Celular | Celular, tema escuro | Mapa por UF |
| --- | --- | --- |
| ![Painel comercial no celular](https://raw.githubusercontent.com/integrall-tech/archboard/main/flutter/archboard_flutter/doc/screenshots/celular-claro.png) | ![Painel comercial no celular, tema escuro](https://raw.githubusercontent.com/integrall-tech/archboard/main/flutter/archboard_flutter/doc/screenshots/celular-escuro.png) | ![Mapa de vendas por UF](https://raw.githubusercontent.com/integrall-tech/archboard/main/flutter/archboard_flutter/doc/screenshots/mapa.png) |

![Painel comercial no tablet](https://raw.githubusercontent.com/integrall-tech/archboard/main/flutter/archboard_flutter/doc/screenshots/tablet.png)

![Telão em canvas de 1920 × 1080](https://raw.githubusercontent.com/integrall-tech/archboard/main/flutter/archboard_flutter/doc/screenshots/telao.png)

As imagens são geradas pelos painéis de demonstração do exemplo: `cd example && flutter test test_capturas`.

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

Widgets nativos: `kpi-card`, `counter`, `gauge`, `ring-progress` e `goal-bar`; os doze gráficos da v1 (`line`, `area`, `column`,
`bar`, `stacked`, `grouped`, `pie`, `donut`, `radar`, `scatter`, `funnel` e `combo`, com o `fl_chart`; o funil é
desenho próprio); `data-table` e `ranking`; os de conteúdo `rich-text`, `date-time`, `marquee` e `image`; os controles
`select`, `date-range`, `search`, `button` e `switch`; e as estruturas `container`, `group`, `tabs` e `carousel`; e os widgets de telão `panel-title` (com relógio), `frame`
e `backdrop` (cor ou gradiente linear); e o mapa coroplético `choropleth-br`. O radar
precisa de pelo menos três categorias. O `iframe` não tem versão nativa (ADR-014).

O mapa por UF usa o recorte do IBGE que vem no pacote ("Fonte: IBGE", limites aproximados; ver `NOTICE`). Para o mapa
por município, o app informa a malha, já decodificada, no parâmetro `geojson`:

```dart
ArchBoardViewer(api: api, releaseId: id, geojson: {'br-municipios': jsonDecode(malhaDosMunicipios)});
```

Estruturas desenham os filhos (widgets com `parent`) numa grade interna com o breakpoint pela largura do pai ou, no
canvas, em pixels relativos ao pai. Controles ligados a uma variável (`props.variable`) mostram o valor e as opções dela
e gravam a escolha, como os filtros. A imagem vem do repositório do tenant pelo cliente da API, com o token, e fica só
em memória. No texto rico, só link `https` vira link, e quem abre é o app:

```dart
ArchBoardViewer(api: api, slot: 'vendax.comercial', aoAbrirLink: (uri) => launchUrl(uri));
```

O carrossel e o letreiro param com as animações desligadas no aparelho e, em movimento, têm botão de pausa.

Widgets do app entram pelo mesmo contrato, por `type`, e substituem os nativos de mesmo nome
(`widgets: [DefinicaoDeWidget(...)]`). Widget sem versão nativa segue o parâmetro `mobile.unsupported-widget` do
tenant: aviso no lugar dele (`notice`, o padrão) ou nada (`hide`).

## Exemplo

`example/` é um app que abre um painel de demonstração sem servidor (`flutter run`), ou o painel de um servidor do
ArchBoard com `--dart-define=ARCHBOARD_URL=...`, `ARCHBOARD_TOKEN` e `ARCHBOARD_SLOT`. Ver `example/README.md`.

## Canvas e tela cheia

Painéis em canvas (telão) aparecem com a tela fixa do painel escalada para a largura e a altura disponíveis, conforme
o ajuste do painel: `contain` (padrão) preserva a proporção, `cover` preenche e corta pelo centro, `stretch` ocupa
tudo. O botão de tela cheia abre só o painel numa rota por cima do app, sem as barras do sistema; o voltar do aparelho
ou o botão de sair retornam.

## Blueprint e navegação

O visualizador roda o blueprint do painel com o mesmo motor e a mesma linguagem de expressões do web: condição,
transformação, variável, temporizador (pausado em segundo plano), visibilidade (o espaço fica na grade), popup (de
grupo do painel ou de outro painel por slot) e navegação. Os limites vêm do tenant (`blueprint.enabled`,
`blueprint.max-steps` e os limites das expressões, em `/settings/viewer`).

O visualizador não navega sozinho. Um nó `navigate` chama `aoNavegar` com a rota declarada no tenant
(`blueprint.navigate-routes`) e os parâmetros calculados, ou com outro painel por slot:

```dart
ArchBoardViewer(
  api: api,
  slot: 'vendax.comercial',
  aoNavegar: (pedido) => switch (pedido) {
    NavegarParaRota(:final rota, :final parametros) =>
      Navigator.pushNamed(context, rota, arguments: parametros),
    NavegarParaPainel(:final slot, :final variaveis) => Navigator.push(context, MaterialPageRoute(
        builder: (_) => Scaffold(body: ArchBoardViewer(api: api, slot: slot, variables: variaveis)))),
  },
);
```

## Tempo real

Widgets ligados a um dataset `stream` recebem os dados por um canal SSE do servidor (`/streams/{dataset}`), com o
token do app, um canal por dataset, compartilhado pelos widgets que o usam. Em `replace`, cada entrega troca os dados;
em `append`, acrescenta e guarda as últimas `window` linhas. Ao cair, o canal reconecta com espera crescente e retoma
do último evento (`Last-Event-ID`); recusa do servidor (limite, permissão) só é tentada de novo um minuto depois. Em
segundo plano, os canais fecham e reabrem ao voltar.

O contador mostra o sinal ao vivo no canto (verde ao vivo, âmbar reconectando, com anel quando houve amostragem);
os widgets que não aceitam tempo real mostram aviso. Os nós `stream` do blueprint recebem as mensagens do mesmo canal.
Dados de tempo real não vão para a guarda do aparelho. O transporte `websocket` está adiado no servidor (ADR-011,
adendo, item 5); o pacote usa o SSE.

## Sem conexão

Com `mobile.offline-cache` ligado no tenant (o padrão), o visualizador guarda a última publicação e os últimos dados de
cada widget na `guarda` que o app passar. Sem conexão, o painel já visto abre com eles e com a hora da atualização;
quando a conexão volta, recarrega e a indicação some. Recusa do servidor (401, 403, 404) não abre o que foi guardado.

**Uma guarda por usuário:** a pasta tem de ser só daquele usuário e tenant, senão os dados de um aparecem para outro
no mesmo aparelho. Sem `guarda`, nada é gravado. O token não é guardado.

**Onde fica a pasta.** Recomendamos a pasta de cache do app (`getApplicationCacheDirectory()`, do `path_provider`):

- fica fora do backup do iOS (`Library/Caches`) e do backup automático do Android (`cacheDir`) [confirmado], então os
  dados do painel não vão para a nuvem nem para outro aparelho restaurado;
- o sistema pode apagá-la quando falta espaço. Para a guarda isso só quer dizer que o painel não abre sem conexão até a
  próxima visita [inferência].

A pasta de suporte (`getApplicationSupportDirectory()`) entra no backup nas duas plataformas [confirmado]. Se o app
a usar, precisa tirá-la do backup: no iOS, com `NSURLIsExcludedFromBackupKey`; no Android, com as regras de backup
(`fullBackupContent` e `dataExtractionRules`).

**Ao sair:** quando o usuário sai do app, o app apaga a pasta dele. O visualizador não sabe quando há logout.

```dart
final cache = await getApplicationCacheDirectory(); // path_provider, no app
final pasta = Directory('${cache.path}/archboard/$tenantId/$usuarioId');

ArchBoardViewer(
  api: api,
  slot: 'vendax.comercial',
  guarda: GuardaEmArquivos(pasta),
);

// No logout:
if (await pasta.exists()) await pasta.delete(recursive: true);
```

## Teste de imagem

`test/visual` desenha cada widget nativo nos temas claro e escuro, com os dados falsos do protótipo, a hora fixa e as
animações desligadas, e compara com as referências em `test/visual/goldens`, como o teste visual do pacote React. As
referências são do Linux, então o teste só roda no Linux, como no CI. Para gerar ou atualizar as referências num Mac,
com Docker: `sh tool/visual_docker.sh --update-goldens`.

## Licença

Apache-2.0. As dependências estão em `THIRD_PARTY.md` na raiz do repositório.
