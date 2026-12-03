# ADR-010 — Bibliotecas de frontend

- **Status:** Aceito; gráficos, tabelas e mapa coroplético substituídos pelo ADR-020 (30/11/2026)
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O pacote `archboard-react` precisa de gráficos, tabelas, grade arrastável, canvas livre, editor de nós e formulários, todos com licença permissiva e compatíveis com React 19.

## Decisão

Versões, licenças e dependências de par conferidas no registro npm em 28/11/2026. [confirmado]

| Função | Pacote | Versão conferida | Licença | React aceito |
| --- | --- | --- | --- | --- |
| Base | `react` | 19.3.1 | MIT | — |
| Componentes e formulários | `@mantine/core` | 9.8.3 | MIT | ^19.2.0 |
| Gráficos | ~~`@visactor/vchart` + `@visactor/react-vchart`~~, substituído pelo ADR-020 | 2.2.2 | MIT | >=16 |
| Tabelas | ~~`@visactor/vtable` + `@visactor/react-vtable`~~, substituído pelo ADR-020 | 1.26.9 | MIT | ^18.2 ou ^19 |
| Grade | `react-grid-layout` | 2.3.0 | MIT | >=16.3 |
| Editor de nós do blueprint | `@xyflow/react` | 13.0.3 | MIT | >=18 |
| Canvas livre | Motor próprio | — | — | — |
| Linguagem de expressões | Interpretador próprio (ADR-008) | — | — | — |
| Exportar painel como imagem | `html-to-image` (pacote `add-grid-designer`, aprovado em 30/11/2026) | 1.11.13 | MIT, sem dependências | — |
| Mapa coroplético | ~~VChart com GeoJSON registrado~~, ECharts pelo ADR-020 (ADR-015) | — | MIT | — |

Regras:

- Nenhuma dependência entra sem o arquivo LICENSE conferido e registrado em `THIRD_PARTY.md`. A licença declarada no npm não dispensa a conferência do arquivo.
- GPL, AGPL, SSPL e licenças source-available são proibidas, inclusive em dependência transitiva de produção.
- Exceções para APIs Jakarta, dependências de teste e `examples/` estão no ADR-017; para ferramentas que rodam só no build, no ADR-018.
- Não usar a release 2.2.1 do react-grid-layout, marcada pelos mantenedores como defeituosa. [confirmado]
- O pacote exporta os temas de gráfico e de tabela derivados do tema Mantine do hospedeiro (ADR-020).
- As versões acima são o piso. O `package.json` fixa versões exatas e a atualização é feita por pacote de mudança.

## Consequências

- Gráficos e tabelas ficam com um sistema de tema só, derivado do Mantine. A conferência da árvore completa mostrou que a família VisActor não cabia na política de licenças; ver ADR-020.
- O motor de canvas livre é código nosso: seleção, arrasto, redimensionamento, rotação, guias e encaixe.
- O CI roda auditoria de licenças a cada build.
- As dependências de par são compatíveis com React 19 [confirmado]. O teste de integração em execução está registrado abaixo.

## Resultado do spike da grade (29/11/2026)

Tarefa 1.2 do pacote `add-viewer-and-widgets`. react-grid-layout 2.3.0 com React 19.3.1 e Mantine 9.8.3, em `StrictMode`, no Chromium do Playwright 1.65.1. O teste fica no repositório (`web/archboard-react/e2e/grade/`) e roda no CI.

- **Funciona sem ajuste.** O `npm install` resolve as dependências de par sem `--legacy-peer-deps`, e o console não mostra erro nem aviso do React. O componente `Responsive` posiciona pela grade de 24 colunas, com `rowHeight` 16 e margem 8 (ADR-004): um widget de 6×6 mede 136 px de altura. O arrasto informa o novo layout em `onLayoutChange`, e o `dragConfig.cancel` impede que um botão do Mantine dentro do cartão inicie o arrasto. [confirmado]
- **Em tela de celular**, um breakpoint de uma coluna empilha os widgets na ordem de leitura do layout maior. [confirmado]
- **O visualizador calcula o breakpoint**, porque `onBreakpointChange` só dispara quando o breakpoint muda, e não na montagem. A função `getBreakpointFromWidth` do pacote resolve isso. [confirmado]
- **O visualizador monta os layouts de todos os breakpoints.** A regra da spec (o breakpoint maior mais próximo) é do ArchBoard, não do react-grid-layout. [inferência]
- **A grade anima as mudanças de posição** com uma transição CSS de 200 ms. Os testes medem depois que a animação termina. [confirmado]

Na verificação de licenças, o jsdom 31, que traz `lru-cache` 11 (BlueOak-1.0.0), ficou fora do ambiente de teste, e o happy-dom 21 (MIT) entrou no lugar dele. Não houve mudança de biblioteca de produção.

## Resultado do spike do editor de nós (02/12/2026)

Tarefa 3.1 do pacote `add-blueprint`. `@xyflow/react` 13.0.3 com React 19.3.1 e Mantine 9.8.3, em `StrictMode`, no Chromium do Playwright 1.65.1. O teste fica no repositório (`web/archboard-react/e2e/blueprint/`) e roda no CI.

- **Funciona sem ajuste de dependências.** O `npm install` resolve as dependências de par sem `--legacy-peer-deps`, e o console não mostra erro nem aviso do React. Nós próprios com o `Badge` e o `Text` do Mantine, portas nomeadas (`Handle` com `id`), ligação arrastando da saída à entrada, arrasto de nó, zoom pelos controles e pela roda e exclusão pelo teclado (o nó sai com as ligações dele). [confirmado]
- **A recusa de ligação fica no `isValidConnection`.** O spike recusa a ligação que fecha ciclo sem `timer` e aceita o mesmo ciclo pelo `timer`, base da tarefa 3.6. [confirmado]
- **A API da versão 13 mudou em relação à 12.** As mudanças chegam como `NodeChangeset` e `EdgeChangeset`; `applyNodeChanges` e `applyEdgeChanges` não existem mais, e o caminho documentado é `useNodesState` e `useEdgesState`. Exemplos da internet para a versão 12 não servem. [confirmado: `dist/index.d.ts` do pacote]
- **O arrasto começa no primeiro movimento que passa o limiar** (`nodeDragThreshold`, 1 px), e esse movimento não conta para a posição. Para o usuário a diferença é imperceptível; os testes conferem a posição com a tolerância de um passo do mouse. [confirmado]
- **Renderiza no happy-dom 21**, o ambiente dos testes de unidade do pacote. [confirmado]
- **Estilo.** O módulo do editor de blueprint importa `@xyflow/react/dist/style.css`. No build do pacote o import fica externo, e o bundler do hospedeiro o mantém, porque o `@xyflow/react` declara `sideEffects: ["*.css"]`; o hospedeiro não importa nada a mais. Tema claro e escuro: a versão 13 não tem mais a propriedade `colorMode`, e as cores saem de `light-dark()` a partir do `color-scheme` do contêiner. [confirmado: tarefa 3.2]
- **Atribuição.** O componente mostra o link "React Flow" no canto. A licença MIT não o exige, mas o projeto pede que só assinantes do React Flow Pro o escondam e avisa no console quando ele some; fica visível. [confirmado]

Na verificação de licenças, oito pacotes do D3 trazidos pelo `@xyflow/system` são ISC. O decisor admitiu a ISC por adendo ao ADR-017 em 02/12/2026.

## Flutter

As bibliotecas do renderizador Flutter estão no ADR-014.
