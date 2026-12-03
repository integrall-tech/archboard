# ADR-026 — Implementação padrão do assistente de IA

- **Status:** Aceito
- **Data:** 2026-12-03
- **Decisor:** Edson Martins

## Contexto

O ADR-009 define a interface `DesignAssistant` e as ferramentas do agente, e pede uma implementação padrão para o modo serviço, com provedor de modelo configurável. [confirmado]

Restrições que pesam:

- O `archboard-core` só depende do JDK 17 e do Jackson (ADR-003, ADR-016). O JDK traz cliente HTTP (`java.net.http`), que basta para chamar a API de um provedor de modelo. [confirmado]
- Só entram dependências MIT, ISC, Apache-2.0 ou BSD, inclusive transitivas (ADR-010, ADR-017). SDKs de provedores trazem árvores de dependências grandes. [inferência]
- A chave do provedor é segredo da instalação: não pode ir ao navegador nem ficar em parâmetro de tenant (invariante de segredos, RFC-002). [confirmado]
- Quem embarca o ArchBoard pode ter runtime de agentes próprio e registrar um bean `DesignAssistant` (ADR-009). [confirmado]

## Decisão

1. **Módulo opcional `archboard-assistant`.** A implementação padrão fica num módulo novo, publicado como `tech.integrall.archboard:archboard-assistant`. Ele depende só do `archboard-core`, do JDK e do Jackson, sem SDK de provedor. O starter o registra quando o módulo está no classpath e não há bean `DesignAssistant` do hospedeiro.
2. **No núcleo, só o contrato.** O `archboard-core` guarda a interface `DesignAssistant`, as ferramentas, o formato de patch, o aplicador puro e a validação de patch. Nenhuma chamada de rede ao provedor sai do núcleo.
3. **Provedor atrás de interface; o primeiro é o OpenRouter.** O módulo define `ModelProvider` (enviar mensagens com ferramentas, receber texto e chamadas de ferramenta em fluxo, informar tokens usados). O primeiro provedor é o OpenRouter, pela API de chat completions compatível com a da OpenAI, com chamada de ferramentas e streaming, por `java.net.http`. Uma chave só dá acesso a modelos de vários fabricantes:
   - padrão da instalação: `anthropic/claude-haiku-5.5`;
   - alternativa oferecida: `google/gemini-2.5-flash-lite`.
   Outros provedores entram como novas implementações de `ModelProvider`, sem mudar o núcleo nem o designer.
4. **Chave só na instalação.** `archboard.assistant.api-key` vem por variável de ambiente e nunca aparece em `/settings`, em log nem em auditoria. `archboard.assistant.base-url` permite apontar para um proxy da empresa. O tenant escolhe o modelo (`assistant.model`) só entre os que a instalação oferece em `assistant.models`.
5. **Disponibilidade.** `assistant.available` só é verdadeiro quando há bean `DesignAssistant` do hospedeiro ou quando o módulo está presente com `api-key` configurada. Sem isso, o botão não aparece e a API responde 403 com `assistant.unavailable`.
6. **Prompt versionado.** O prompt de sistema fica em arquivo dentro do módulo, versionado com o código. O hash dele entra na auditoria de cada rascunho, para saber qual prompt gerou qual proposta.
7. **Suíte de contrato publicada.** A suíte que toda implementação de `DesignAssistant` precisa passar fica numa classe abstrata de JUnit no test-jar do `archboard-core` (classificador `tests`). O hospedeiro estende a classe e liga a própria implementação; o modelo simulado vem junto.

## Consequências

- Quem não usa o assistente não leva o módulo nem fala com nenhum provedor.
- Um artefato publicado novo: `archboard-assistant`. O test-jar do `archboard-core` já era publicado (classificador `tests`); a suíte do assistente entra nele. [confirmado: `archboard-core-0.5.0-tests.jar` no Maven Central]
- Sem SDK, o módulo mantém o próprio cliente da API do provedor; mudanças de API do provedor exigem atualização do módulo. Como o formato é o compatível com a OpenAI, o mesmo cliente serve a outros gateways e servidores que o falam, trocando `assistant.base-url`. [inferência]
- Modelos diferentes seguem instruções e chamam ferramentas de jeitos diferentes: o conjunto de pedidos de referência roda com cada modelo oferecido antes de ele entrar na lista. [inferência]
- Pedidos do autor saem da instalação para o OpenRouter e, por ele, para o fabricante do modelo escolhido: são dois intermediários de dados, e não um. [inferência]
- Linhas de dados só saem com `assistant.send-data-samples` ligado (ADR-009). [confirmado]
