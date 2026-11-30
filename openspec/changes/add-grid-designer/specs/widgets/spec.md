## ADDED Requirements

### Requirement: Controles

Os controles `select`, `date-range`, `search`, `button` e `switch` SHALL ler o valor de `value` e emitir `change` com o novo valor, sem ler nem gravar variáveis direto; o `search` MUST esperar 300 ms depois da última tecla, e o `button` sem `variable` MUST só emitir `click`.

#### Scenario: Busca

- **WHEN** o usuário digita "Ana" no `search` ligado à variável `vendedor`
- **THEN** um único `change` com "Ana" é emitido 300 ms depois da última tecla

### Requirement: Carrossel acessível

O `carousel` SHALL alternar as páginas no intervalo das props, pausar ao passar o mouse ou focar, oferecer botão de pausa e, com `prefers-reduced-motion`, só trocar de página por ação do usuário.

#### Scenario: Movimento reduzido

- **WHEN** o navegador pede movimento reduzido
- **THEN** o carrossel fica na primeira página até o usuário trocar
