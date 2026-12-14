// Salvamento automático do rascunho (tarefa 1.3; spec designer, "Salvamento automático" e "Gravação sem
// sobrescrever outro autor"). Espera `editor.autosave` depois da última alteração, grava com a revisão
// lida e, em falha, mantém as alterações em memória e tenta de novo; em conflito, para e avisa.
// Fechar o editor não perde a alteração pendente (spec designer, "Fechar o editor sem perder alterações").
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
  /** Gravação em andamento, para quem precisa esperar por ela; nunca rejeita. */
  const inFlight = useRef<Promise<void>>(Promise.resolve());
  const unmounted = useRef(false);
  /** O autor escolheu sair sem salvar: desmontar não grava. Uma alteração nova cancela a escolha. */
  const discarded = useRef(false);
  const backoff = useRef(delayMs);
  const statusRef = useRef(status);
  statusRef.current = status;
  const saveRef = useRef(save);
  saveRef.current = save;

  const doFlush = useCallback(async () => {
    if (timer.current) { clearTimeout(timer.current); timer.current = null; }
    if (statusRef.current === 'conflict') return;
    const { doc, version, savedVersion } = store.getState();
    if (version <= savedVersion) { statusRef.current = 'saved'; setStatus('saved'); return; }
    saving.current = true;
    setStatus('saving');
    let conflict = false;
    try {
      await saveRef.current(doc);
      store.markSaved(version);
      backoff.current = delayMs;
      const now = store.getState();
      statusRef.current = now.version > now.savedVersion ? 'pending' : 'saved';
      setStatus(statusRef.current);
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
        if (!unmounted.current && !discarded.current) timer.current = setTimeout(() => { void flushRef.current(); }, backoff.current);
      }
    } finally {
      saving.current = false;
    }
    // Alteração feita durante a gravação: agenda a próxima.
    const after = store.getState();
    if (after.version > after.savedVersion && !conflict && !timer.current && !unmounted.current && !discarded.current) {
      timer.current = setTimeout(() => { void flushRef.current(); }, delayMs);
    }
  }, [store, delayMs]);
  const flush = useCallback((): Promise<void> => {
    if (saving.current) return Promise.resolve();
    inFlight.current = doFlush();
    return inFlight.current;
  }, [doFlush]);
  const flushRef = useRef(flush);
  flushRef.current = flush;

  useEffect(() => store.subscribe(() => {
    const { version, savedVersion } = store.getState();
    if (version <= savedVersion) return;
    discarded.current = false;
    if (statusRef.current === 'conflict') return;
    if (!saving.current && statusRef.current !== 'error') setStatus('pending');
    if (statusRef.current === 'error') return;
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(() => { void flushRef.current(); }, delayMs);
  }), [store, delayMs]);

  // Desmontado pelo hospedeiro: grava o que falta uma vez, depois da gravação em andamento (que traz a revisão
  // nova). Conflito e "sair sem salvar" não gravam.
  useEffect(() => {
    unmounted.current = false;
    return () => {
      unmounted.current = true;
      if (timer.current) { clearTimeout(timer.current); timer.current = null; }
      if (discarded.current) return;
      if (!saving.current) void flushRef.current();
      else void inFlight.current.then(() => { if (unmounted.current) void flushRef.current(); });
    };
  }, []);

  // Fechar ou recarregar a página com alteração pendente: o navegador pede confirmação.
  const dirty = status !== 'saved';
  useEffect(() => {
    if (!dirty) return;
    const confirmar = (e: BeforeUnloadEvent) => {
      const { version, savedVersion } = store.getState();
      if (version > savedVersion && !discarded.current) e.preventDefault();
    };
    window.addEventListener('beforeunload', confirmar);
    return () => window.removeEventListener('beforeunload', confirmar);
  }, [store, dirty]);

  /** Grava agora, depois da gravação em andamento. Falso se sobrou alteração por gravar (falha ou conflito). */
  const saveBeforeExit = useCallback(async (): Promise<boolean> => {
    if (saving.current) await inFlight.current;
    // Alteração feita enquanto gravava: `pending`, grava de novo.
    do await flushRef.current(); while (statusRef.current === 'pending');
    const { version, savedVersion } = store.getState();
    return version <= savedVersion;
  }, [store]);

  /** O autor confirmou sair sem salvar. */
  const discard = useCallback(() => {
    discarded.current = true;
    if (timer.current) { clearTimeout(timer.current); timer.current = null; }
  }, []);

  /** Depois de recarregar o rascunho atual: volta ao normal. */
  const resolved = useCallback(() => { backoff.current = delayMs; setStatus('saved'); }, [delayMs]);

  return { status, saveNow: flush, resolved, saveBeforeExit, discard };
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
