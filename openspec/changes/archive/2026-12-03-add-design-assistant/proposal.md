# Change: Assistente de IA no designer

## Why

Montar um painel do zero pede conhecer o catálogo de widgets e de datasets. Um assistente que propõe o painel a partir de um pedido em texto encurta esse caminho, desde que o autor mantenha a decisão final.

## What Changes

- Adiciona a interface `DesignAssistant` e as ferramentas do agente ao núcleo.
- Adiciona o formato de patch e a validação de patch.
- Adiciona a API de sessões com resposta em SSE.
- Adiciona a gaveta do assistente e a camada de rascunho ao designer.
- Adiciona a implementação padrão do agente para o modo serviço e a suíte de contrato para implementações do hospedeiro.
- Adiciona configuração por tenant: ligar ou desligar, provedor de modelo, orçamento, envio de amostras de dados.

## Impact

- Specs novas: `design-assistant`.
- Referências: ADR-009 e adendo de 03/12/2026; ADR-026; RFC-004 (seção 2); RFC-005.
- Artefato publicado novo: `archboard-assistant`; o test-jar do `archboard-core` passa a ser publicado.
- Contrato de tela: gaveta `assistant` e estado de rascunho da tela `designer-grid` do protótipo.
