# Change: Validação da publicação aceita `{{periodo.inicio}}` e `{{periodo.fim}}`

## Why

Os dois visualizadores, React (`visualizador/variaveis.ts`) e Flutter (`visualizador/variaveis.dart`), resolvem um parâmetro `{{periodo.inicio}}` pelo caminho dentro do valor da variável [confirmado]. Já a validação antes de publicar (`editor/validacao.ts`) compara o caminho inteiro com as chaves das variáveis e acusa "A variável periodo.inicio não existe no painel" [confirmado]. Assim, um painel que funciona na pré-visualização não publica.

O defeito apareceu no VendaX, no roteiro de navegador do pacote `paineis-pelo-archboard` (08/12/2026). O template Comercial passa o período à porta analítica como `de: "{{periodo.inicio}}"` e `ate: "{{periodo.fim}}"`, e a publicação dá 12 problemas.

## What Changes

- Parâmetro de widget que referencia a parte de um período passa na validação: `{{<variável>.inicio}}` e `{{<variável>.fim}}`, quando `<variável>` é do tipo `dateRange` [confirmado: são os campos que o visualizador entrega, spec `viewer`].
- A referência é lida como o visualizador a lê, com espaços em volta (`{{ periodo.fim }}`). Antes, o espaço entrava no nome e a validação acusava variável inexistente [confirmado pelo teste].
- Outro caminho continua bloqueado como variável inexistente: variável que não existe, parte que não existe (`{{periodo.meio}}`) ou caminho em variável que não é período (`{{filial.x}}`).

## Impact

- Specs: `designer` (requisito novo "Parâmetro com a parte de um período").
- Código: `web/archboard-react` (`src/editor/validacao.ts` e teste). Sem mudança no núcleo Java nem no Flutter.
- Publicação: `@archbase/archboard-react` 0.7.1, para o VendaX adotar.
