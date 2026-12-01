# Tasks: add-grid-designer

## 0. Núcleo e esquema (ADR-022, ADR-023)

- [x] 0.1 `GET /settings/effective` para quem edita painéis
- [x] 0.2 Interface `TargetDirectory`, `GET /release-targets` e suíte de contrato da interface
- [x] 0.3 Resumo da lista de painéis com `layoutMode` e destinos da publicação ativa
- [x] 0.4 Gravação otimista do rascunho: `ETag`, `If-Match` e 409 `dashboard.conflict`
- [x] 0.5 Esquema v1: `parent`, `interactions` e chaves de `style`; tipos gerados; validação do pai no núcleo; exemplos do corpus de concordância
- [x] 0.6 Visualizador: filtro cruzado por `interactions`, controles ligados a variáveis, estilo por widget e widgets de estrutura

## 1. Estrutura do editor

- [x] 1.1 Store por instância, com modelo de comando `apply` e `revert`
- [x] 1.2 Casca do editor com as cinco áreas, seguindo o protótipo
- [x] 1.3 Salvamento automático do rascunho e indicador de estado
- [x] 1.4 Atalhos de teclado e ajuda de atalhos

## 2. Painel esquerdo

- [x] 2.1 Biblioteca de componentes por categoria, com busca e arrastar para a grade
- [x] 2.2 Lista de camadas com renomear, ocultar, bloquear e reordenar
- [x] 2.3 Lista de datasets com contrato de saída
- [x] 2.4 Editor de variáveis globais

## 3. Grade

- [x] 3.1 Arrastar, redimensionar e compactar com react-grid-layout
- [x] 3.2 Edição por breakpoint e ação de redefinir a partir de outro
- [x] 3.3 Seleção múltipla, copiar, colar, duplicar, excluir
- [x] 3.4 Widgets de estrutura `tabs`, `container`, `group` e `carousel` com widgets filhos: ADR do campo de widget pai no esquema v1, validação no núcleo (pai existente, sem ciclo, de categoria estrutura), exibição no visualizador e edição no designer (RFC-003, seção 4.1)

## 4. Painel direito

- [x] 4.1 Gerador de formulário a partir de `configSchema`
- [x] 4.2 Aba de dados: escolha de dataset compatível, mapeamento de campos, parâmetros, prévia das linhas
- [x] 4.3 Aba de estilo e aba de interação (filtro cruzado)
- [x] 4.4 Configuração do painel: tema, paleta, espaçamento, fundo, atualização

## 5. Filtros

- [x] 5.1 Controles `select`, `date-range`, `search`, `button`, `switch`
- [x] 5.2 Gerenciador de filtros globais no cabeçalho
- [x] 5.3 Filtro cruzado por evento `select` de gráficos e tabelas

## 6. Versões e publicação

- [x] 6.1 Histórico de versões com restauração
- [x] 6.2 Validação antes de publicar, com lista de problemas clicável
- [x] 6.3 Diálogo de publicação com destino por papel, usuário e slot
- [x] 6.4 Reversão de publicação

## 7. Telas de apoio

- [x] 7.1 Lista de painéis com busca, estado e ações
- [x] 7.2 Catálogo de datasets e formulário de dataset `sql`, `provider` e `static`
- [x] 7.3 Cadastro de conexões SQL com teste de somente leitura
- [x] 7.4 Tela de parâmetros do tenant gerada do catálogo (tela `tenant-settings` do protótipo)
- [x] 7.5 Exportar painel como imagem (`html-to-image`, ADR-010), conforme `export.image.enabled`
- [x] 7.6 Núcleo: `GET /settings/viewer` com os parâmetros efetivos do visualizador (ADR-023, adendo)

## 8. Testes

- [ ] 8.1 E2E por tela do contrato, com os mesmos `data-testid` e dados falsos do protótipo
- [ ] 8.2 Comparação automática protótipo × construído para cada tela: regiões `data-testid` e valores visíveis, sem cores e fontes
- [ ] 8.3 Teste de desfazer e refazer para cada comando
