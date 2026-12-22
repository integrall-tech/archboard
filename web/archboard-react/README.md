<p align="center"><img src="https://raw.githubusercontent.com/integrall-tech/archboard/main/docs/marca/archboard-logo-1086.png" alt="ArchBoard" width="360"></p>

# @archbase/archboard-react

Visualizador de painéis do [ArchBoard](https://github.com/integrall-tech/archboard) para React: provider, cliente da API, `DashboardViewer` e o catálogo de widgets da v1 (indicadores, gráficos, tabelas, conteúdo e mapa do Brasil). Os gráficos usam ECharts, e as tabelas, TanStack Table com componentes Mantine. O tema segue o Mantine do hospedeiro.

## Instalação

```bash
npm install @archbase/archboard-react @mantine/core @mantine/hooks react react-dom
```

React 19 e Mantine 9 são dependências de par.

## Uso

O `ArchBoardProvider` fica dentro do `MantineProvider`. A API é a do núcleo ArchBoard, embarcado (`archboard-spring-boot-starter`) ou em modo serviço:

```tsx
import '@mantine/core/styles.css';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider, DashboardViewer, builtinWidgets } from '@archbase/archboard-react';

<MantineProvider>
  <ArchBoardProvider baseUrl="/api/archboard/v1" getToken={() => auth.token()} locale="pt-BR" widgets={builtinWidgets}>
    <DashboardViewer releaseId={id} variables={{ periodo: '2026-11' }} />
  </ArchBoardProvider>
</MantineProvider>
```

- `releaseId` exibe uma publicação; `slot` deixa o servidor escolher a publicação do usuário.
- `variables` passa valores do hospedeiro para as variáveis do painel.
- `palettes` (no provider) informa as paletas do tenant; `geojson` informa o recorte de municípios (`br-municipios`).
- Widgets próprios entram pelo mesmo contrato: `widgets={[...builtinWidgets, meuWidget]}`.

O navegador nunca envia SQL, URL ou credencial: só a chave do dataset e os parâmetros. O escopo do usuário sai do token, no servidor.

### Telão pelo link de exibição

Para uma TV sem usuário logado, quem publica o painel cria um link de exibição com escopo fixo e validade. O hospedeiro serve uma rota pública com o `DashboardDisplay`, sem `getToken`:

```tsx
<MantineProvider forceColorScheme="dark">
  <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets}>
    <DashboardDisplay onAccessEnded={(code) => console.info(code)} />
  </ArchBoardProvider>
</MantineProvider>
```

Os links são criados no editor, pelo histórico de publicações (botão "Links de exibição"). Passe ao `DashboardEditor` a função que monta o endereço da sua rota pública, para o editor mostrar o link completo na criação: `<DashboardEditor dashboardId={id} displayUrl={(t) => `${location.origin}/telao#t=${t}`} />`.

O token vem do fragmento do endereço (`https://exemplo.com/telao#t=<token>`), que o navegador não envia ao servidor, e vai à API só no cabeçalho `Authorization: Display`. O componente retira o token da barra de endereço e o guarda na sessão da aba, para a TV que recarrega a página continuar exibindo. A exibição ocupa a janela, sem barra de filtros; o cursor some depois de 3 segundos parado, e o botão de tela cheia aparece quando o mouse se move. Se o link for revogado ou vencer, a tela troca pelo aviso de acesso encerrado.

Quando o hospedeiro escolhe um valor fora do painel (a filial, o CD) e o passa em `variables` ao `DashboardViewer`, passe o mesmo `variables` ao `DashboardEditor`: o autor edita com dados, e o valor não é gravado no rascunho.

### Envio agendado

Com a agenda disponível no tenant (`schedule.enabled` e as interfaces do hospedeiro, ADR-031), a lista de painéis (`DashboardList`) mostra "Agendar envio" em cada painel publicado. A ação abre a gaveta `DashboardSchedules`, que também pode ser usada sozinha: `<DashboardSchedules dashboardId={id} />`. Ela lista as agendas, cria e altera (frequência, dia, hora no fuso do tenant, formato, grupos e canal), pausa, retoma e exclui, e mostra o histórico de envios da agenda escolhida. Quem não tem a ação de agendar recebe a recusa do servidor.

A imagem ou o PDF que vai na mensagem é desenhado por um navegador sem tela, que abre a página de desenho do hospedeiro (`archboard.render.page-url`). Essa página monta só o `DashboardSnapshot`, sem `getToken`:

```tsx
<MantineProvider forceColorScheme="light">
  <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets}>
    <DashboardSnapshot />
  </ArchBoardProvider>
</MantineProvider>
```

O tíquete de uso único vem do fragmento (`#ticket=…`) e vai à API só no cabeçalho `Authorization: Render`. O painel aparece sem barra de filtros nem botões, na altura natural. Quando todos os widgets terminam, o elemento raiz recebe `data-archboard-snapshot="ready"`; se algum falhar, `"error"`, com o código em `data-archboard-snapshot-error`, e o envio vai para o histórico como falha. Imagens do repositório de arquivos não aparecem no painel enviado.

Idiomas incluídos: pt-BR, en-US e es.

Na aba Dados do editor, cada parâmetro do dataset aparece pelo tipo: lista de escolha quando a fonte declara `options` (escolha múltipla em `stringList`, na ordem escolhida), interruptor em `boolean`, e texto nos demais. Um valor ligado a variável (`{{variavel}}`) continua como referência.

## Licença

Apache-2.0. O recorte das Unidades da Federação embutido é a malha territorial do IBGE (Fonte: IBGE); ver `NOTICE`.
