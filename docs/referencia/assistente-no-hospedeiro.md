# Assistente de IA: implementação padrão e implementação do hospedeiro

Referência da tarefa 3.3 do pacote `add-design-assistant` (ADR-009 e adendo de 03/12/2026, ADR-026, RFC-004, seção 2).

O designer conversa com o assistente pela API de sessões. O núcleo chama o agente só pela interface `DesignAssistant`. Há duas formas de ter um agente:

1. o módulo `archboard-assistant`, com a implementação padrão sobre uma API compatível com a da OpenAI (por padrão, o OpenRouter);
2. uma implementação do hospedeiro, sobre o runtime de agentes que ele já tem.

Sem nenhuma das duas, o assistente fica indisponível: o botão não aparece e a API responde 403 com `assistant.unavailable`. [confirmado: `ArchBoardAutoConfiguration.archBoardAssistantService`]

## 1. Implementação padrão (`archboard-assistant`)

Acrescente a dependência ao lado do starter:

```xml
<dependency>
    <groupId>tech.integrall.archboard</groupId>
    <artifactId>archboard-assistant</artifactId>
    <version>${archboard.version}</version>
</dependency>
```

Configure a instalação (RFC-005). A chave vem de variável de ambiente e nunca sai do servidor:

| Chave | Exemplo |
| --- | --- |
| `archboard.assistant.api-key` | variável `ARCHBOARD_ASSISTANT_APIKEY` com a chave do OpenRouter |
| `archboard.assistant.base-url` | `https://openrouter.ai/api/v1` (padrão) ou o proxy da empresa |
| `archboard.assistant.default-model` | `anthropic/claude-haiku-5.5` (padrão) |
| `archboard.assistant.models` | modelos que o tenant pode escolher em `assistant.model` |

### Chave por tenant: conexão `llm`

Em vez da chave da instalação, cada tenant pode ter a própria (ADR-026, adendo):

1. Na tela de Conexões, quem gere conexões cria uma conexão do tipo `llm`, com a URL base do provedor (por exemplo `https://openrouter.ai/api/v1`) e a chave como segredo. O segredo é cifrado e nunca volta na API.
2. O host da URL precisa estar em `http.allowed-hosts` do tenant.
3. Em Parâmetros, `assistant.connection` recebe a chave da conexão. Apontar para conexão de outro tipo, inexistente ou sem segredo é recusado.

Com conexão própria, o tenant escolhe qualquer modelo do provedor em `assistant.model`. Com a chave da instalação, só os de `assistant.models`. Dataset que aponta para uma conexão `llm` é recusado.

### Ordem de escolha

1. O bean `DesignAssistant` do hospedeiro.
2. A conexão `llm` do tenant (`assistant.connection`).
3. `archboard.assistant.api-key` da instalação.

Sem nenhum dos três, o assistente fica indisponível para o tenant. [confirmado: `AssistenteApiTest`, `AssistantServiceTest`]

O módulo depende só do `archboard-core`, do JDK e do Jackson. O prompt de sistema fica em `sistema.md`, dentro do módulo, e o hash dele entra na auditoria de cada rascunho (`promptVersion`).

## 2. Implementação do hospedeiro

Registre um bean que implemente `tech.integrall.archboard.core.assistente.DesignAssistant`:

```java
@Bean
DesignAssistant designAssistant(MeuRuntimeDeAgentes runtime) {
    return (request, tools, events) -> runtime.responder(request, tools, events);
}
```

### O que a implementação recebe

- `AssistantRequest`:
  - a mensagem do autor;
  - o histórico da sessão;
  - o idioma do autor (`locale`);
  - o modelo escolhido pelo tenant (`model`);
  - `cancelled()`, verdadeiro quando o designer fechou a conexão.
- `AssistantTools`: as ferramentas, já presas à sessão, ao usuário e ao painel. `AssistantToolSpecs.definitions()` traz nome, descrição e esquema de argumentos de cada uma, prontos para entregar ao modelo. Para repassar uma chamada do modelo, use `tools.call(nome, argumentos)`.
- `AssistantEventSink`: por onde sai o texto da resposta.

### Regras (conferidas pela suíte de contrato)

1. O texto da resposta sai como `AssistantEvent.Text`. Os eventos `tool`, `draft`, `question`, `done` e `error` são do núcleo; a implementação não os emite.
2. O painel só muda pelas ferramentas: o agente propõe com `proposePatch` e mostra com `renderDraft`. Não há ferramenta para aplicar: quem aplica é o autor.
3. O resultado de cada ferramenta volta ao modelo no turno seguinte. Patch recusado traz as violações (`assistant.patch.*`), para o agente corrigir ou perguntar.
4. Depois de `askUser`, a resposta termina: o autor responde na próxima mensagem.
5. A cada chamada ao modelo, informe os tokens usados até ali com `tools.reportTokens(total)`. Quando o orçamento do tenant acaba, as ferramentas lançam `AssistantBudgetExceededException`; deixe a exceção passar, e o núcleo encerra a mensagem com `assistant.budget.exceeded`.
6. Com `cancelled()` verdadeiro, pare o quanto antes, sem chamar mais ferramentas.
7. Linhas de dados só chegam ao agente por `listDatasets`, e só com `assistant.send-data-samples` ligado no tenant. Não leia dados por outro caminho.
8. Se o prompt for seu, devolva uma versão dele em `promptVersion()`, para a auditoria.

### Suíte de contrato

A suíte fica no test-jar do `archboard-core` (classe `tech.integrall.archboard.core.contrato.DesignAssistantContract`). Estenda a classe e ligue o seu runtime ao modelo simulado:

```java
class MeuAssistenteContractTest extends DesignAssistantContract {
    @Override
    protected DesignAssistant assistantWith(SimulatedModel model) {
        // No lugar do modelo de verdade, cada turno vem de model.next(resultadosDasFerramentasDoTurnoAnterior).
        return new MeuAssistente(new ModeloDoRoteiro(model));
    }
}
```

O modelo simulado devolve, a cada turno, texto, chamadas de ferramenta e tokens. A suíte confere:
- o texto como evento;
- o rascunho pelas ferramentas;
- o erro de patch de volta ao modelo;
- o fim depois de `askUser`;
- o orçamento de chamadas e de tokens;
- o cancelamento.

A implementação padrão passa na mesma suíte. [confirmado: `DefaultDesignAssistantContractTest`]

```xml
<dependency>
    <groupId>tech.integrall.archboard</groupId>
    <artifactId>archboard-core</artifactId>
    <version>${archboard.version}</version>
    <type>test-jar</type>
    <scope>test</scope>
</dependency>
```

O test-jar do `archboard-core` é publicado junto com o jar principal (classificador `tests`). [confirmado: `archboard-core-0.5.0-tests.jar` no Maven Central; a suíte do assistente entra nele a partir da 0.6.0]

## 3. Pedidos de referência

O conjunto fica em `java/archboard-assistant/src/test/resources/tech/integrall/archboard/assistant/pedidos-de-referencia.json`. Cada caso tem o pedido, o resultado esperado (widget criado com tipo e dataset, campo alterado, pergunta ao autor) e o roteiro do modelo simulado.

- **No CI**, a cada build: o roteiro passa pelo laço, pelas ferramentas e pela validação reais, sem chave nem custo (`PedidosDeReferenciaTest`).
- **Com o modelo real**, só localmente (ADR-009, adendo, item 10), quando o prompt (`sistema.md`) ou o modelo mudar. A chave fica no ambiente local e nunca no GitHub:

```bash
cd java
OPENROUTER_API_KEY=... mvn -pl archboard-assistant -am test -Pavaliacao-ia
# Outro modelo: OPENROUTER_MODEL=google/gemini-2.5-flash-lite
```

O relatório no fim da execução mostra, por caso, se passou, os tokens e as ferramentas usadas, e o que falhou. Sem `OPENROUTER_API_KEY`, o teste é ignorado. [confirmado: `AvaliacaoComModeloRealTest`]

