# Change: Biblioteca de componentes com ícones

## Why

O decisor entregou um ícone para cada tipo de widget do catálogo (`docs/marca/icones-widgets`) e pediu a biblioteca do painel esquerdo com o ícone e o nome embaixo, em tamanho legível, e que o hospedeiro também possa trocar esses ícones.

## What Changes

- Biblioteca em ladrilhos: ícone de 56 px em cima e o nome embaixo; arrastar e clicar para adicionar continuam iguais.
- Abas do painel esquerdo (Componentes, Camadas, Datasets, Variáveis) com ícone em cima do rótulo.
- Ícone de cada tipo, nesta ordem: o do hospedeiro (`icons={{ 'widget:<tipo>': ... }}`), o do campo `icon` da definição do widget quando é imagem (URL ou data URI), o do pacote, e as iniciais do tipo sem nenhum. Abas trocáveis por `componentsTab`, `layersTab`, `datasetsTab`, `variablesTab`.
- Ícones só do editor em módulo separado: o hospedeiro que usa só o visualizador não os leva no bundle.

## Impact

- Specs: `designer` (requisito "Biblioteca com ícones").
- Código: `web/archboard-react` (`src/icones`, `Biblioteca`, abas do painel esquerdo); RFC-003, seção 5.1.
