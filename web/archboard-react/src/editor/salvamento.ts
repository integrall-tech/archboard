// Salvamento automático do rascunho (tarefa 1.3; spec designer, "Salvamento automático" e "Gravação sem
// sobrescrever outro autor"). Espera `editor.autosave` depois da última alteração, grava com a revisão
// lida e, em falha, mantém as alterações em memória e tenta de novo; em conflito, para e avisa.
import { useCallback, useEffect, useRef, useState } from 'react';
import { ArchBoardProblem } from '../api/problema';
import type { Dashboard } from '../modelo';
import type { EditorStore } from './store';

export type SaveStatus = 'saved' | 'pending' | 'saving' | 'error' | 'conflict';

/** Código do servidor para revisão desatualizada (ADR-023). */
export const CONFLICT_CODE = 'dashboard.conflict';
/** Espera máxima entre novas tentativas depois de falha. */
export const MAX_RETRY_MS = 60_000;

/** Duração do catálogo ("5s", "500ms", "2m") em milissegundos. */
export function parseDuration(value: unknown, fallbackMs: number): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  const m = typeof value === 'string' ? /^\s*(\d+(?:\.\d+)?)\s*(ms|s|m|h)?\s*$/.exec(value) : null;
  if (!m) return fallbackMs;
  const n = Number(m[1]);
  const unit = m[2] ?? 'ms';
  return Math.round(n * (unit === 'h' ? 3_600_000 : unit === 'm' ? 60_000 : unit === 's' ? 1000 : 1));
}

export interface AutosaveOptions {
  store: EditorStore;
  /** Grava o documento; devolve depois de gravado. Erro com `code` `dashboard.conflict` é conflito. */
  save: (doc: Dashboard) => Promise<void>;
  delayMs: number;
}

export function useAutosave({ store, save, delayMs }: AutosaveOptions) {
  const [status, setStatus] = useState<SaveStatus>('saved');
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const saving = useRef(false);
  const backoff = useRef(delayMs);
  const statusRef = useRef(status);
  statusRef.current = status;
  const saveRef = useRef(save);
  saveRef.current = save;

  const flush = useCallback(async () => {
    if (timer.current) { clearTimeout(timer.current); timer.current = null; }
    if (saving.current || statusRef.current === 'conflict') return;
    const { doc, version, savedVersion } = store.getState();
    if (version <= savedVersion) { setStatus('saved'); return; }
    saving.current = true;
    setStatus('saving');
    let conflict = false;
    try {
      await saveRef.current(doc);
      store.markSaved(version);
      backoff.current = delayMs;
      const now = store.getState();
      setStatus(now.version > now.savedVersion ? 'pending' : 'saved');
    } catch (e) {
      if (e instanceof ArchBoardProblem && e.code === CONFLICT_CODE) {
        conflict = true;
        statusRef.current = 'conflict';
        setStatus('conflict');
      } else {
        statusRef.current = 'error';
        setStatus('error');
        // Nova tentativa, com espera crescente; as alterações continuam no store.
        backoff.current = Math.min(MAX_RETRY_MS, Math.max(delayMs, backoff.current * 2));
        timer.current = setTimeout(() => { void flushRef.current(); }, backoff.current);
      }
    } finally {
      saving.current = false;
    }
    // Alteração feita durante a gravação: agenda a próxima.
    const after = store.getState();
    if (after.version > after.savedVersion && !conflict && !timer.current) {
      timer.current = setTimeout(() => { void flushRef.current(); }, delayMs);
    }
  }, [store, delayMs]);
  const flushRef = useRef(flush);
  flushRef.current = flush;

  useEffect(() => store.subscribe(() => {
    const { version, savedVersion } = store.getState();
    if (version <= savedVersion || statusRef.current === 'conflict') return;
    if (!saving.current && statusRef.current !== 'error') setStatus('pending');
    if (statusRef.current === 'error') return;
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(() => { void flushRef.current(); }, delayMs);
  }), [store, delayMs]);

  useEffect(() => () => { if (timer.current) clearTimeout(timer.current); }, []);

  /** Depois de recarregar o rascunho atual: volta ao normal. */
  const resolved = useCallback(() => { backoff.current = delayMs; setStatus('saved'); }, [delayMs]);

  return { status, saveNow: flush, resolved };
}

/** O rascunho não pôde ser gravado (erro ou conflito): publicar ou versionar usaria um documento antigo. */
export class UnsavedDraftError extends Error {
  constructor() { super('editor.nao-gravado'); this.name = 'UnsavedDraftError'; }
}

/**
 * Grava agora e confirma que o rascunho do servidor é o que está no editor; espera uma gravação já em
 * andamento terminar. Falha com {@link UnsavedDraftError}.
 */
export async function ensureSaved(store: EditorStore, saveNow: () => Promise<void>, tries = 50): Promise<void> {
  for (let i = 0; i < tries; i++) {
    await saveNow();
    const { version, savedVersion } = store.getState();
    if (version <= savedVersion) return;
    await new Promise((r) => setTimeout(r, 100));
  }
  throw new UnsavedDraftError();
}
