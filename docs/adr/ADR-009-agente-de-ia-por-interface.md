# ADR-009 — Agente de IA do designer por interface

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O designer terá um assistente que monta e ajusta painéis. O produto hospedeiro pode já ter runtime de agentes e provedor de modelo. O modo serviço precisa funcionar sem isso.

## Decisão

O núcleo define a interface `DesignAssistant` e o conjunto de ferramentas que o agente recebe:

| Ferramenta | Efeito |
| --- | --- |
| `listWidgetTypes` | Catálogo de widgets com contrato de dados |
| `listDatasets` | Datasets visíveis ao usuário, com campos e unidades |
| `getDashboardContext` | JSON do painel, seleção e modo de layout |
| `proposePatch` | Envia um patch; o núcleo valida contra o esquema |
| `renderDraft` | Mostra o patch numa camada de pré-visualização |
| `askUser` | Pede um dado que falta |

O agente não tem ferramenta para aplicar o patch. Só o usuário confirma, e a confirmação entra na pilha de desfazer.

- Modo embarcado: o hospedeiro fornece a implementação de `DesignAssistant` sobre o seu runtime de agentes.
- Modo serviço: implementação padrão com provedor de modelo configurável.

O agente recebe só metadados. Linhas de dados do tenant não vão ao modelo, salvo opção explícita do tenant. A IA pode ser desligada por tenant.

## Consequências

- O núcleo não se amarra a um runtime de agentes nem a um provedor.
- As ferramentas são o contrato estável; trocar o runtime não muda o designer.
- A implementação do hospedeiro precisa passar na suíte de contrato do `DesignAssistant`.

## Streaming

A resposta do agente ao designer usa SSE, com os eventos `text`, `tool`, `draft`, `question`, `done` e `error`. [decidido]

## Configuração

Ligar ou desligar, provedor e modelo, orçamento por mensagem e envio de amostras de dados são parâmetros por tenant (ADR-015).
