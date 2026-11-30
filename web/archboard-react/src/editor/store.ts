// Estado do editor (RFC-003, seção 7): um store por instância de DashboardEditor, criado ao montar e
// descartado ao desmontar. Toda alteração do documento passa por um comando, com desfazer e refazer.
import type { Dashboard } from '../modelo';
import type { Command } from './comandos';

export type EditorBreakpoint = 'lg' | 'md' | 'sm' | 'xs';

export interface EditorState {
  doc: Dashboard;
  /** Ids selecionados, na ordem da seleção. */
  selection: readonly string[];
  /** Breakpoint em edição. */
  breakpoint: EditorBreakpoint;
  /** Conta as alterações do documento; o salvamento compara com `savedVersion`. */
  version: number;
  savedVersion: number;
  canUndo: boolean;
  canRedo: boolean;
}

export interface EditorStore {
  getState(): EditorState;
  subscribe(listener: () => void): () => void;
  execute(command: Command): void;
  undo(): boolean;
  redo(): boolean;
  select(ids: readonly string[]): void;
  setBreakpoint(bp: EditorBreakpoint): void;
  /** Versão gravada no servidor (o salvamento chama ao terminar). */
  markSaved(version: number): void;
  /** Troca o documento inteiro (recarregar depois de conflito): o histórico recomeça. */
  reset(doc: Dashboard): void;
}

/** Passos de desfazer quando o parâmetro do tenant não chega: o mínimo da spec. */
export const MIN_UNDO_STEPS = 100;

export function createEditorStore(initial: Dashboard, options: { undoSteps?: number } = {}): EditorStore {
  const limit = Math.max(MIN_UNDO_STEPS, Math.floor(options.undoSteps ?? MIN_UNDO_STEPS));
  let undoStack: Command[] = [];
  let redoStack: Command[] = [];
  let state: EditorState = {
    doc: initial, selection: [], breakpoint: 'lg', version: 0, savedVersion: 0, canUndo: false, canRedo: false,
  };
  const listeners = new Set<() => void>();

  const set = (patch: Partial<EditorState>) => {
    state = { ...state, ...patch, canUndo: undoStack.length > 0, canRedo: redoStack.length > 0 };
    listeners.forEach((l) => l());
  };
  // Seleção sem widgets que sumiram (desfazer uma inclusão, por exemplo).
  const alive = (doc: Dashboard, ids: readonly string[]) => {
    const exist = new Set((doc.widgets ?? []).map((w) => w.id));
    return ids.filter((id) => exist.has(id));
  };

  return {
    getState: () => state,
    subscribe(listener) {
      listeners.add(listener);
      return () => { listeners.delete(listener); };
    },
    execute(command) {
      const doc = command.apply(state.doc);
      undoStack.push(command);
      if (undoStack.length > limit) undoStack = undoStack.slice(undoStack.length - limit);
      redoStack = [];
      set({ doc, version: state.version + 1, selection: alive(doc, state.selection) });
    },
    undo() {
      const command = undoStack.pop();
      if (!command) return false;
      redoStack.push(command);
      const doc = command.revert(state.doc);
      set({ doc, version: state.version + 1, selection: alive(doc, state.selection) });
      return true;
    },
    redo() {
      const command = redoStack.pop();
      if (!command) return false;
      undoStack.push(command);
      const doc = command.apply(state.doc);
      set({ doc, version: state.version + 1, selection: alive(doc, state.selection) });
      return true;
    },
    select(ids) { set({ selection: alive(state.doc, ids) }); },
    setBreakpoint(breakpoint) { set({ breakpoint }); },
    markSaved(version) { set({ savedVersion: Math.max(state.savedVersion, version) }); },
    reset(doc) {
      undoStack = [];
      redoStack = [];
      set({ doc, selection: [], version: state.version + 1, savedVersion: state.version + 1 });
    },
  };
}
