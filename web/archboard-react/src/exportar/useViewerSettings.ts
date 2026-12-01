// Parâmetros efetivos do visualizador (ADR-023, adendo). Sem resposta (servidor antigo ou erro), a
// exportação fica desligada: na dúvida, a ação não aparece.
import { useEffect, useState } from 'react';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { EditorSettings } from '../api/tipos';

export function useViewerSettings(): EditorSettings | null {
  const { api } = useArchBoard();
  const [settings, setSettings] = useState<EditorSettings | null>(null);
  useEffect(() => {
    const controller = new AbortController();
    api.getViewerSettings({ signal: controller.signal }).then(
      (s) => { if (!controller.signal.aborted) setSettings(s); },
      () => { if (!controller.signal.aborted) setSettings({}); },
    );
    return () => controller.abort();
  }, [api]);
  return settings;
}

/** Ligado só quando o tenant diz que sim. */
export const exportEnabled = (s: EditorSettings | null) => s?.['export.image.enabled'] === true;
