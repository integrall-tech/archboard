# ADR-028 — Importação atômica de pacotes

- **Status:** Aceito
- **Data:** 2026-12-04
- **Decisor:** Edson Martins

## Contexto

A spec `packaging` exige gravar a importação de um pacote "em uma única transação". O cenário "Falha no meio da importação" diz que, se um painel falha, nenhum painel do pacote é gravado. O adendo de 04/12/2026 ao ADR-012 define o conteúdo do pacote e a importação sem estado no servidor, mas não diz como a gravação fica atômica. [confirmado]

Hoje cada loja do núcleo (`DashboardStore`, `DatasetStore`, `AssetStore`) abre a própria transação a cada chamada, e o núcleo não tem como juntar várias gravações numa só. O hospedeiro pode fornecer lojas próprias, que o núcleo não controla. [confirmado]

Alternativas consideradas:

1. **Operação de importação inteira numa interface própria**, implementada numa única transação do banco.
2. **Transação compartilhada entre as lojas.** Uma interface de transação no núcleo, com o `ArchBoardPersistence` reaproveitando a transação aberta na thread. Muda todas as lojas JPA e não garante atomicidade com lojas do hospedeiro.
3. **Compensação.** Grava item a item e desfaz o que já foi gravado se algo falha. Uma queda no meio deixa o tenant pela metade.

## Decisão

1. **`PackageImportStore`.** Interface nova no núcleo com uma operação, `importAll(tenantId, batch)`. O `batch` traz tudo o que a análise e a escolha do usuário decidiram:
   - os painéis a criar, com o id do pacote;
   - os painéis a substituir, como rascunho novo do painel existente;
   - os datasets a criar;
   - os arquivos a criar.

   A operação grava tudo ou nada. A regra fica no núcleo (`PackageService`), que valida, migra e monta o lote; a loja só grava.
2. **Implementação padrão** no `archboard-jpa`, numa única transação, com suíte de contrato no núcleo. O contrato confere que, com um item inválido no meio do lote (por exemplo, id repetido), nada fica gravado.
3. **Sem implementação:** quando o hospedeiro fornece lojas próprias e nenhum `PackageImportStore`, a importação responde `package.import.unavailable` (501). A análise e a exportação continuam disponíveis.
4. **Ids preservados.** O painel novo é gravado com o id do pacote. Assim, uma segunda importação do mesmo pacote, ou de um ambiente para outro (homologação para produção), aparece como conflito, com as opções criar cópia, substituir ou ignorar:
   - a cópia ganha id novo;
   - substituir grava um rascunho novo do painel existente e mantém publicações e versões, com registro na auditoria;
   - ignorar não grava nada.
5. **Arquivos do pacote:**
   - id ausente no tenant: o arquivo é criado com o mesmo id;
   - id presente com o mesmo conteúdo (mesmo sha256): o arquivo é reaproveitado;
   - id presente com outro conteúdo: o arquivo ganha id novo, e as referências `props.asset` dos widgets `image` dos painéis do pacote são reescritas.

   Todo arquivo passa pela conferência de tipo do repositório (RFC-003, seção 4).
6. **Pacote mais novo.** Com `formatVersion` maior que a suportada (1), a análise recusa com `package.format.unsupported`, informando a versão suportada e a `editorVersion` do manifesto, que é a versão mínima do editor necessária. Um painel com `schemaVersion` maior que a conhecida é recusado pela leitura do formato (ADR-012, item 4).

## Consequências

- O núcleo ganha uma interface de armazenamento a mais (`PackageImportStore`), com contrato. As lojas existentes não mudam.
- Um hospedeiro com lojas próprias que queira importar pacotes implementa `importAll`.
- A atomicidade vale para o banco do ArchBoard. Cache e auditoria são registrados depois da gravação, só se ela der certo.
