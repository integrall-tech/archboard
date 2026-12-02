## ADDED Requirements

### Requirement: Filho de estrutura no canvas

Num painel com `layout.mode = canvas`, o núcleo SHALL aceitar no filho de uma estrutura o `placement` de canvas, em pixels relativos ao canto do pai, com as mesmas regras de pai, ciclo e profundidade do ADR-022.

#### Scenario: Grupo no canvas

- **WHEN** um painel em canvas tem um `group` e dois filhos com `placement` `{ "x": 10, "y": 20, "w": 200, "h": 100, "rotation": 0, "z": 1 }`
- **THEN** o painel é válido, e o mesmo filho com `placement` de grade é recusado
