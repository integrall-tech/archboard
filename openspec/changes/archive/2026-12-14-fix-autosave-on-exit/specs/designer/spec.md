## ADDED Requirements

### Requirement: Fechar o editor sem perder alterações

O editor SHALL gravar a alteração pendente ao ser desmontado pelo hospedeiro, sem esperar `editor.autosave`, e MUST NOT gravar depois de um conflito de revisão. O comando "Sair" SHALL fechar o editor somente com o rascunho gravado ou com a confirmação do autor de sair sem salvar. Com alteração pendente, fechar ou recarregar a página SHALL pedir confirmação pelo navegador.

#### Scenario: Aba do hospedeiro fechada logo depois de editar

- **WHEN** o autor altera o painel e o hospedeiro desmonta o editor antes de `editor.autosave`
- **THEN** o rascunho é gravado uma vez, com a última alteração

#### Scenario: Desmontado durante uma gravação

- **WHEN** o autor altera o painel enquanto uma gravação está em andamento e o hospedeiro desmonta o editor
- **THEN** a alteração é gravada assim que a gravação em andamento termina, com a revisão que ela devolveu

#### Scenario: Desmontado depois de conflito

- **WHEN** o editor está em conflito de revisão e o hospedeiro o desmonta
- **THEN** nenhuma gravação é enviada, e o rascunho do outro autor permanece

#### Scenario: Sair com falha de rede

- **WHEN** o autor aciona "Sair" e a gravação falha
- **THEN** o editor continua aberto, com as alterações, e oferece "Continuar editando" e "Sair sem salvar"

#### Scenario: Recarregar a página

- **WHEN** há alteração pendente e o autor recarrega a página
- **THEN** o navegador pede confirmação antes de recarregar

#### Scenario: Nada a gravar

- **WHEN** o rascunho já está gravado e o autor sai, ou o hospedeiro desmonta o editor
- **THEN** o editor fecha sem gravação nova e sem pergunta
