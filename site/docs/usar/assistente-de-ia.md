---
title: Assistente de IA
---

# Assistente de IA

O autor descreve o que o painel precisa mostrar, e o assistente propõe as alterações. A proposta aparece como **rascunho** por cima do painel, com as marcas Novo, Alterado e Removido. **Nada entra sem o autor aceitar**, e aceitar é um único passo de desfazer.

![Assistente de IA com rascunho](/img/telas/assistente-rascunho.png)

```mermaid
sequenceDiagram
  autonumber
  actor A as Autor
  participant G as Gaveta do assistente
  participant S as Núcleo (AssistantService)
  participant M as Modelo de IA
  A->>G: "Adicione um medidor com o atingimento da meta"
  G->>S: mensagem (SSE)
  loop ferramentas, dentro do orçamento
    S->>M: pedido + ferramentas
    M-->>S: chamada de ferramenta (catálogo, contrato de dataset...)
    S-->>M: resultado, só metadados
  end
  M-->>S: patch proposto
  S->>S: valida o patch (esquema, catálogo, datasets visíveis, grade)
  S-->>G: rascunho
  A->>G: Aceitar, ajustar ou descartar
```

## O que o assistente vê

Só metadados: o catálogo de widgets, os contratos dos datasets visíveis ao usuário e a estrutura do painel. Linhas de dados só vão ao modelo se o tenant ligar a opção, e com limite de linhas. O assistente não tem poderes administrativos e não publica.

## Modelo e chave

O núcleo chama o assistente pela interface `DesignAssistant`, que o produto pode implementar. A implementação padrão (`archboard-assistant`) usa uma API compatível com a da OpenAI, como o OpenRouter. A chave fica numa conexão `llm` do tenant ou, na falta dela, na instalação.
