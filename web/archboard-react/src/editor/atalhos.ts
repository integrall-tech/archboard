// Atalhos de teclado do editor (tarefa 1.4). Ctrl no Windows e Linux, ⌘ no macOS; os dois valem.
import { useEffect, useRef } from 'react';

export interface Shortcut {
  /** Teclas para a ajuda (ex.: "Mod+Z"). */
  keys: string;
  /** Chave de mensagem da ação. */
  label: string;
  match: (e: KeyboardEvent) => boolean;
  /** Vale mesmo com o foco num campo de texto. */
  inInputs?: boolean;
}

const mod = (e: KeyboardEvent) => e.ctrlKey || e.metaKey;
const key = (e: KeyboardEvent) => e.key.toLowerCase();

export const SHORTCUTS = {
  undo: { keys: 'Mod+Z', label: 'editor.atalho.desfazer', match: (e) => mod(e) && !e.shiftKey && key(e) === 'z' },
  redo: { keys: 'Mod+Shift+Z / Mod+Y', label: 'editor.atalho.refazer', match: (e) => mod(e) && ((e.shiftKey && key(e) === 'z') || key(e) === 'y') },
  save: { keys: 'Mod+S', label: 'editor.atalho.salvar', match: (e) => mod(e) && key(e) === 's', inInputs: true },
  deselect: { keys: 'Esc', label: 'editor.atalho.limpar-selecao', match: (e) => e.key === 'Escape' },
  remove: { keys: 'Delete', label: 'editor.atalho.excluir', match: (e) => !mod(e) && (e.key === 'Delete' || e.key === 'Backspace') },
  duplicate: { keys: 'Mod+D', label: 'editor.atalho.duplicar', match: (e) => mod(e) && !e.shiftKey && key(e) === 'd' },
  copy: { keys: 'Mod+C', label: 'editor.atalho.copiar', match: () => false },
  paste: { keys: 'Mod+V', label: 'editor.atalho.colar', match: () => false },
  help: { keys: '?', label: 'editor.atalho.ajuda', match: (e) => e.key === '?' && !mod(e) },
} satisfies Record<string, Shortcut>;

export type ShortcutName = keyof typeof SHORTCUTS;

const TEXT_INPUTS = new Set(['text', 'search', 'email', 'number', 'password', 'url', 'tel', 'date', 'datetime-local', 'month', 'time', 'week']);

/** Foco num campo onde se digita: os atalhos de uma tecla não valem (botões, rádios e caixas, sim). */
export const typing = (t: EventTarget | null) => {
  const el = t as HTMLElement | null;
  if (!el || typeof el.closest !== 'function') return false;
  if (el instanceof HTMLInputElement) return TEXT_INPUTS.has(el.type);
  return !!el.closest('textarea, select, [contenteditable="true"], [role="combobox"], [role="textbox"]');
};

/** Liga os atalhos enquanto o editor está montado. */
export function useShortcuts(handlers: Partial<Record<ShortcutName, () => void>>) {
  const ref = useRef(handlers);
  ref.current = handlers;
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      for (const [name, s] of Object.entries(SHORTCUTS) as [ShortcutName, Shortcut][]) {
        const handler = ref.current[name];
        if (!handler || !s.match(e)) continue;
        if (typing(e.target) && !s.inInputs) return;
        e.preventDefault();
        handler();
        return;
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);
}

/** Texto das teclas no sistema da pessoa: ⌘ no macOS, Ctrl nos demais. */
export function keysLabel(keys: string): string {
  const mac = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform ?? '');
  return keys.replace(/Mod/g, mac ? '⌘' : 'Ctrl');
}
