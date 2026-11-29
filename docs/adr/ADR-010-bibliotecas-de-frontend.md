# ADR-010 — Bibliotecas de frontend

- **Status:** Aceito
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
| Gráficos | `@visactor/vchart` + `@visactor/react-vchart` | 2.2.2 | MIT | >=16 |
| Tabelas | `@visactor/vtable` + `@visactor/react-vtable` | 1.26.9 | MIT | ^18.2 ou ^19 |
| Grade | `react-grid-layout` | 2.3.0 | MIT | >=16.3 |
| Editor de nós do blueprint | `@xyflow/react` | 13.0.3 | MIT | >=18 |
| Canvas livre | Motor próprio | — | — | — |
| Linguagem de expressões | Interpretador próprio (ADR-008) | — | — | — |
| Mapa coroplético | VChart com GeoJSON registrado (ADR-015) | — | MIT | — |

Regras:

- Nenhuma dependência entra sem o arquivo LICENSE conferido e registrado em `THIRD_PARTY.md`. A licença declarada no npm não dispensa a conferência do arquivo.
- GPL, AGPL, SSPL e licenças source-available são proibidas, inclusive em dependência transitiva de produção.
- Exceções para APIs Jakarta, dependências de teste e `examples/` estão no ADR-017; para ferramentas que rodam só no build, no ADR-018.
- Não usar a release 2.2.1 do react-grid-layout, marcada pelos mantenedores como defeituosa. [confirmado]
- O pacote exporta os temas de VChart e VTable derivados do tema Mantine do hospedeiro.
- As versões acima são o piso. O `package.json` fixa versões exatas e a atualização é feita por pacote de mudança.

## Consequências

- Gráficos e tabelas ficam na mesma família (VisActor), com um sistema de tema só.
- O motor de canvas livre é código nosso: seleção, arrasto, redimensionamento, rotação, guias e encaixe.
- O CI roda auditoria de licenças a cada build.
- As dependências de par são compatíveis com React 19 [confirmado]. Resta o teste de integração em execução, que é tarefa do pacote `add-viewer-and-widgets`, e não mais uma decisão.

## Flutter

As bibliotecas do renderizador Flutter estão no ADR-014.
