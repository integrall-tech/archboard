# Change: O editor não perde a última alteração ao fechar

## Why

O editor grava o rascunho `editor.autosave` depois da última alteração: 5 s por padrão e no mínimo 1 s [confirmado: RFC-005 e `SettingsCatalog.java`]. Quem fecha o editor antes disso pode perder o que fez, por três caminhos:

1. **O hospedeiro desmonta o editor.** Acontece ao fechar a aba do hospedeiro ou ao navegar para outra rota. O `useAutosave` cancela a gravação agendada e não grava [confirmado: `web/archboard-react/src/editor/salvamento.ts`].
2. **"Sair" com falha na gravação.** O botão grava antes de sair, mas a falha e o conflito não chegam a quem chamou: o editor fecha assim mesmo e a alteração some [confirmado: `DashboardEditor.tsx`, `onExit` depois de `saveNow`]. Isso contraria o requisito "Salvamento automático", que manda manter as alterações em memória quando o salvamento falha.
3. **A página é fechada ou recarregada.** Não há aviso [confirmado: não há `beforeunload` no pacote].

O primeiro caso foi achado na integração com o VendaX CRM (14/12/2026), na leitura do código. Vale para todos os hospedeiros.

## What Changes

- **Editor desmontado com alteração pendente:** grava na hora, uma vez. Se uma gravação estiver em andamento, grava assim que ela terminar, com a revisão nova. Depois de um conflito não grava, para não sobrescrever outro autor.
- **"Sair" só fecha com o rascunho gravado.** Se a gravação falhar ou houver conflito, o editor fica aberto e pergunta: "Continuar editando" ou "Sair sem salvar".
- **Página fechada ou recarregada com alteração pendente:** o navegador pede confirmação. O texto é o do próprio navegador.

Sem parâmetro novo: não perder a alteração não varia por tenant, e a espera continua sendo `editor.autosave`.

## Limites

- Ao desmontar não há onde mostrar erro: se essa única gravação falhar, a alteração se perde. O hospedeiro que quiser garantia usa o "Sair".
- Quem reabre o mesmo painel antes de essa gravação terminar pode ler o rascunho anterior. Nesse caso a próxima gravação recebe o aviso de conflito que já existe, e nada é sobrescrito [inferência].

## Impact

- Specs: `designer` (requisito novo "Fechar o editor sem perder alterações").
- Código: `web/archboard-react` (`src/editor/salvamento.ts`, `src/editor/DashboardEditor.tsx`, mensagens em pt-BR, en-US e es, e testes). Sem mudança no núcleo Java nem no Flutter.
- API pública: `onExit` passa a ser chamado só depois de gravar ou de o autor confirmar a saída. A assinatura não muda.
- Publicação: `@archbase/archboard-react` 0.8.1, para os hospedeiros adotarem.
