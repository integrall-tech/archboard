# Tasks: add-design-assistant

## 1. Núcleo

- [ ] 1.1 Interface `DesignAssistant` e tipos de evento da sessão
- [ ] 1.2 Ferramentas: `listWidgetTypes`, `listDatasets`, `getDashboardContext`, `proposePatch`, `renderDraft`, `askUser`
- [ ] 1.3 Formato de patch e aplicador puro (painel + patch → painel)
- [ ] 1.4 Validação de patch: esquema, tipos registrados, datasets visíveis ao usuário, sobreposição no layout
- [ ] 1.5 Endpoint que recebe do frontend o catálogo de tipos de widget com `aiDescription`

## 2. Sessão

- [ ] 2.1 Endpoints de sessão e de mensagem, com resposta em SSE
- [ ] 2.2 Orçamento de tokens e de chamadas de ferramenta por mensagem
- [ ] 2.3 Persistência da sessão por painel e auditoria do patch e da decisão
- [ ] 2.4 Configuração por tenant

## 3. Implementações

- [ ] 3.1 Implementação padrão com provedor de modelo configurável
- [ ] 3.2 Suíte de contrato do `DesignAssistant` com modelo simulado
- [ ] 3.3 Guia para o hospedeiro implementar a interface sobre o próprio runtime de agentes

## 4. Designer

- [ ] 4.1 Gaveta do assistente com histórico, envio e cancelamento
- [ ] 4.2 Camada de rascunho destacando widgets novos, alterados e removidos
- [ ] 4.3 Ações aceitar, ajustar e descartar; aceitar como um passo de desfazer
- [ ] 4.4 Pergunta do agente respondida na própria gaveta
- [ ] 4.5 Pedido a partir da seleção atual

## 5. Testes

- [ ] 5.1 Conjunto de pedidos de referência com painel esperado, avaliado a cada mudança de prompt
- [ ] 5.2 Patch inválido é recusado e o agente recebe o erro
- [ ] 5.3 Verificação de que nenhuma linha de dados vai ao modelo com a opção desligada
- [ ] 5.4 E2E do fluxo pedido → rascunho → aceitar → desfazer
