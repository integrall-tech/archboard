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

## Adendo de 03/12/2026 — Detalhes para a implementação (add-design-assistant, grupo 0)

Proposto no PR de especificação do pacote; o merge do PR vale como aceite.

1. **Ids provisórios.** Widget novo no patch usa id provisório (`novo-1`, `novo-2`…). Ao aceitar, o designer troca pelos ids definitivos, e as referências dentro do mesmo patch acompanham.
2. **`updateWidget` com lista branca.** `set` aceita só caminhos sob `props.`, `data.`, `style.` e `placement.`. Outro caminho é recusado com `assistant.patch.path-not-allowed`.
3. **Sem `setBlueprint` nesta versão.** O grafo de interações fica com o autor. As demais operações da RFC-004, seção 2.2, ficam como estão.
4. **Erros de validação com código.** `assistant.patch.schema`, `assistant.patch.widget-type`, `assistant.patch.dataset`, `assistant.patch.overlap`, `assistant.patch.path-not-allowed` e `assistant.patch.widget-not-found`, com o caminho da operação. O erro volta ao agente como resultado de `proposePatch`, para ele corrigir ou perguntar.
5. **Catálogo de widgets pela sessão.** O frontend manda o catálogo de tipos (tipo, versão, categoria, contrato de dados e `aiDescription` no idioma do usuário) no corpo de `POST /assistant/sessions`. Assim o agente vê os widgets do hospedeiro também. O núcleo trata o catálogo como dado não confiável: confere a forma, limita o tamanho e cruza com `widgets.enabled-types`.
6. **Eventos SSE com conteúdo.** `text {delta}`, `tool {name, status}`, `draft {draftId, summary, patch}`, `question {text}`, `done {tokens, toolCalls}` e `error {code}`.
7. **Decisão registrada.** `POST /assistant/sessions/{id}/drafts/{draftId}/decision` com `accepted` ou `discarded`. "Ajustar" é uma mensagem nova, com o rascunho atual no contexto do agente.
8. **Orçamento.** Passar de `assistant.max-tokens-per-message` ou de `assistant.max-tool-calls` encerra a mensagem com `error {code: "assistant.budget.exceeded"}`. Um rascunho válido já proposto continua de pé.
9. **Amostras de dados.** Só com `assistant.send-data-samples` ligado, `listDatasets` traz até `assistant.max-sample-rows` linhas por dataset, lidas com o escopo do usuário.
10. **Pedidos de referência.** No CI, o conjunto roda com o modelo simulado e respostas gravadas, sem segredo nem custo. Com o modelo real, roda só na máquina de quem avalia, com a chave no ambiente local, por um comando documentado; nenhuma chave de provedor fica no GitHub (decisão do decisor em 03/12/2026).
11. **Persistência e auditoria.** Sessões e mensagens ficam em tabelas próprias (migração `V6`), por painel e usuário. Eventos de auditoria `assistant.draft.proposed` (resumo do patch e hash do prompt) e `assistant.draft.decided` (decisão); a retenção segue `audit.retention-days`.
12. **Implementação padrão:** ver ADR-026.
