# ADR-022 — Widget pai no esquema do painel

- **Status:** Aceito
- **Data:** 2026-11-30
- **Decisor:** Edson Martins

## Contexto

O catálogo da v1 tem widgets de estrutura (`tabs`, `container`, `group`, `carousel`) que contêm outros widgets (RFC-003, seção 4). O esquema v1 (ADR-012) guarda os widgets numa lista plana, sem relação de pai e filho. A tarefa 3.4 do pacote `add-grid-designer` pede o campo de widget pai por ADR, com validação no núcleo, exibição no visualizador e edição no designer.

## Decisão

1. **Campo `parent` no widget**, opcional: `{ "id": "<widget pai>", "slot": "<chave>" }`. Sem `parent`, o widget está na grade do painel. A lista `widgets` continua plana: a ordem dos filhos é a ordem da lista.
2. **Grade interna.** O filho é posicionado numa grade própria do pai, com as colunas, a altura de linha, o espaçamento e os breakpoints do painel. O `placement` do filho usa as mesmas chaves (`lg`, `md`, `sm`, `xs`) e se refere a essa grade interna. O breakpoint da grade interna é escolhido pela largura do pai, não da janela.
3. **Slot.** Em `tabs`, `slot` é a chave da aba; em `carousel`, a chave da página. Em `container` e `group`, `slot` não é usado.
4. **Papel de cada estrutura.** `container` desenha um cartão com título opcional; `group` só agrupa para seleção e movimento no editor, sem moldura; `tabs` mostra um filho por aba; `carousel` alterna páginas.
5. **Validação no núcleo**, ao salvar e ao publicar:
   - o pai existe no mesmo painel;
   - não há ciclo;
   - o pai é de tipo de estrutura (`tabs`, `container`, `group`, `carousel`);
   - a profundidade é de no máximo 3 níveis de estrutura;
   - em `tabs` e `carousel`, o `slot` é uma das chaves declaradas nas props do pai.
   A profundidade é regra do formato, não parâmetro: ela limita o que o visualizador web e o Flutter precisam desenhar.
6. **Compatibilidade.** O campo é aditivo e opcional: painéis existentes continuam válidos, e o `schemaVersion` fica em 1 (ADR-012, item 5). Um visualizador antigo que ignore `parent` mostra os filhos na grade do painel.

7. **No canvas livre** (adendo de 01/12/2026, pacote `add-free-canvas`). Num painel com `layout.mode = canvas`, o `placement` do filho é o de canvas (`x`, `y`, `w`, `h`, `rotation`, `z`), em pixels **relativos ao canto do pai**, e não uma grade interna. O `group` é o retângulo que envolve os filhos: mover, girar ou redimensionar o grupo leva os filhos junto (a rotação do grupo se aplica sobre a dos filhos). "Agrupar" cria um `group` no retângulo dos selecionados e converte a posição deles para relativa; "desagrupar" faz o inverso e exclui o grupo; cada um é um único passo de desfazer. As outras estruturas (`tabs`, `container`, `carousel`) seguem a mesma regra de posição relativa no canvas. A profundidade máxima continua 3.

## Consequências

- O visualizador desenha cada estrutura com a própria grade (react-grid-layout) e repassa os mesmos dados, tema e variáveis.
- O designer arrasta widgets para dentro e para fora das estruturas e edita a grade interna com o mesmo editor.
- Excluir uma estrutura exclui os filhos, num comando único de desfazer.
- O renderizador Flutter (pacote `add-flutter-renderer`) segue a mesma regra.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Filhos aninhados dentro do widget pai (`children`) | Quebra a lista plana que o núcleo, o blueprint, a IA e os pacotes percorrem; mover um widget vira mover subárvore |
| Lista de ids de filhos nas props do pai | Dois lugares para a mesma relação; um pode contradizer o outro |
| Grade interna com colunas próprias por estrutura | Mais uma escolha para o autor sem ganho claro; a de 24 colunas já se divide bem |
