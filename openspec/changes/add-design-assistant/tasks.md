# Tasks: add-design-assistant

## 0. Especificação

- [x] 0.1 ADR-026 (implementação padrão), adendo ao ADR-009, RFC-004 seção 2 e RFC-005 detalhados
- [x] 0.2 Adendo ao ADR-026: chave do provedor numa conexão `llm` do tenant

## 1. Núcleo

- [x] 1.1 Interface `DesignAssistant` e tipos de evento da sessão
- [x] 1.2 Ferramentas: `listWidgetTypes`, `listDatasets`, `getDashboardContext`, `proposePatch`, `renderDraft`, `askUser`
- [x] 1.3 Formato de patch e aplicador puro (painel + patch → painel), com ids provisórios e lista branca de caminhos
- [x] 1.4 Validação de patch: esquema, tipos do catálogo da sessão e de `widgets.enabled-types`, datasets visíveis ao usuário, sobreposição no layout; códigos `assistant.patch.*`
- [x] 1.5 Catálogo de tipos de widget com `aiDescription` recebido no corpo de `POST /assistant/sessions`, tratado como dado não confiável

## 2. Sessão

- [x] 2.1 Endpoints de sessão, de mensagem (SSE, cancelamento ao fechar) e de decisão do rascunho
- [x] 2.2 Orçamento de tokens e de chamadas de ferramenta por mensagem
- [x] 2.3 Persistência da sessão por painel (migração `V6`) e auditoria `assistant.draft.proposed` e `assistant.draft.decided`
- [x] 2.4 Configuração por tenant e da instalação (`assistant.api-key`, `assistant.base-url`, `assistant.default-provider`, `assistant.default-model`, `assistant.models`, `assistant.max-sample-rows`)

## 3. Implementações

- [x] 3.1 Módulo `archboard-assistant`: implementação padrão com `ModelProvider` e o provedor OpenRouter (API compatível com a da OpenAI) por `java.net.http`; prompt versionado
- [x] 3.2 Suíte de contrato do `DesignAssistant` com modelo simulado, no test-jar do `archboard-core`
- [x] 3.3 Guia para o hospedeiro implementar a interface sobre o próprio runtime de agentes
- [x] 3.4 Conexão `llm` (migração `V7`), `assistant.connection` com prioridade sobre a chave da instalação, disponibilidade por tenant e provedor montado pela conexão (ADR-026, adendo)

## 4. Designer

- [x] 4.1 Gaveta do assistente com histórico, envio e cancelamento
- [x] 4.2 Camada de rascunho destacando widgets novos, alterados e removidos
- [x] 4.3 Ações aceitar, ajustar e descartar; aceitar como um passo de desfazer
- [x] 4.4 Pergunta do agente respondida na própria gaveta
- [x] 4.5 Pedido a partir da seleção atual
- [x] 4.6 Formulário da conexão `llm` na tela de Conexões

## 5. Testes

- [ ] 5.1 Conjunto de pedidos de referência com painel esperado: no CI com modelo simulado; com o modelo real só localmente, por comando documentado
- [ ] 5.2 Patch inválido é recusado e o agente recebe o erro
- [ ] 5.3 Verificação de que nenhuma linha de dados vai ao modelo com a opção desligada
- [ ] 5.4 E2E do fluxo pedido → rascunho → aceitar → desfazer
