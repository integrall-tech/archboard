# Marca do ArchBoard

| Arquivo | Uso |
| --- | --- |
| `archboard-logo.png` | Logotipo original (2172 × 724, fundo transparente) |
| `archboard-logo-1086.png` | Logotipo reduzido, para READMEs e documentos |
| `archboard-icone.png` | Ícone original (1278 × 1230, fundo transparente) |
| `archboard-icone-512.png`, `archboard-icone-192.png` | Ícone para aplicação web e avatar |
| `archboard-icone-64.png` | Favicon (copiado em `web/archboard-react/e2e/public/favicon.png`) |

O logotipo tem texto azul-escuro: em fundo escuro, usar o ícone ou um fundo claro atrás do logotipo.

O pacote React não mostra a marca nos componentes: `DashboardViewer` e o editor ficam dentro do produto hospedeiro, que usa a própria marca.

## Ícones da interface (`icones/`)

Conjunto de 20 ícones coloridos (PNG 128 × 128, fundo transparente), no azul da marca, entregues pelo decisor em 01/12/2026. Originais em `icones/`; o pacote React usa versões de 48 px embutidas como data URI em `web/archboard-react/src/icones/imagens.ts`, geradas por `scripts/gerar-icones.sh` (uma exportação por ícone, para o build do hospedeiro descartar os não usados).

| Ícone | Onde está |
| --- | --- |
| `atualizar` | Redefinir breakpoint |
| `filtrar` | Filtros globais |
| `ferramentas` | Atalhos |
| `assistente` | Assistente |
| `hierarquia` | Blueprint |
| `visualizar` | Pré-visualizar |
| `exportar-imagem` | Exportar PNG (editor e visualizador) |
| `historico` | Histórico |
| `publicar` | Publicar |
| `pasta` | Salvar como template |
| `bloquear`, `camadas`, `dispositivos`, `duplicar`, `editar`, `excluir`, `grafico`, `novo`, `selecionar`, `varinha-magica` | Ainda sem uso |

Os botões da barra mostram só o ícone (36 px, ícone de 24 px), com dica no ponteiro e no foco do teclado; o nome da ação é o rótulo acessível (`aria-label`), e o ícone é decorativo (`alt=""`). O hospedeiro troca qualquer ícone da barra pela propriedade `icons` do `ArchBoardProvider` (RFC-003, seção 5.1).

## Ícones dos widgets (`icones-widgets/`)

Um ícone por tipo de widget do catálogo, mais `datasets` e `variables` para as abas do painel esquerdo; PNG de 256 × 256 entregues pelo decisor em 01/12/2026. O `goal-bar` foi desenhado em 01/01/2027, no mesmo estilo, com o pacote `add-goal-bar-and-received-ranking`. O pacote usa versões de 112 px (nítidas a 56 px) em `web/archboard-react/src/icones/widgets.ts`, geradas pelo mesmo `scripts/gerar-icones.sh`. Ficam num módulo só do editor: o hospedeiro que usa só o visualizador não os leva.
