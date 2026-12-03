# Change: Blueprint de interações

## Why

Filtros e variáveis globais cobrem a maior parte das interações. O que sobra (detalhamento em popup, visibilidade condicional, navegação, reação a mensagens) precisa de um editor visual, sem abrir espaço para script livre.

## What Changes

- Adiciona o bloco `blueprint` ao modelo, com nós e ligações.
- Adiciona a linguagem de expressões restrita, com interpretador em TypeScript e em Java e suíte de conformidade comum.
- Adiciona o editor de blueprint ao designer.
- Adiciona o motor de execução no visualizador, com limite de passos e console de depuração.
- Adiciona os nós `widget`, `condition`, `transform`, `variable`, `timer`, `visibility`, `popup`, `navigate` e `stream`.

## Impact

- Specs novas: `blueprint`.
- Referências: ADR-008 (e adendo), ADR-010; RFC-004 (seção 1.3), RFC-005; `docs/referencia/linguagem-de-expressoes.md`.
- Contrato de tela: tela `blueprint` do protótipo.
