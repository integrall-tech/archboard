# Change: Designer em grade

## Why

Com painéis sendo exibidos, os autores precisam montá-los sem editar JSON. O designer em grade cobre os painéis do dia a dia e define a estrutura de tela que o canvas livre, o blueprint e a IA vão reutilizar.

## What Changes

- Adiciona `DashboardEditor` ao pacote React.
- Implementa cabeçalho, painel esquerdo (componentes, camadas, datasets, variáveis), canvas em grade, painel direito e rodapé.
- Implementa comandos com desfazer e refazer, salvamento automático e atalhos.
- Implementa configuração de dados por widget, com datasets filtrados pelo contrato.
- Implementa variáveis globais, filtros globais e filtro cruzado.
- Implementa os widgets de estrutura (`tabs`, `container`, `group`, `carousel`) com widgets filhos, vindos do pacote `add-viewer-and-widgets`; o campo de widget pai no esquema entra por ADR.
- Implementa versões, validação e publicação com destino.
- Adiciona a lista de painéis e o catálogo de datasets como telas.

## Impact

- Specs novas: `designer`.
- Referências: ADR-004; RFC-003, RFC-004 (seções 1.1, 1.2 e 3).
- Contrato de tela: telas `dashboards-list`, `designer-grid`, `datasets`, `publish-dialog` e `viewer` do protótipo.
