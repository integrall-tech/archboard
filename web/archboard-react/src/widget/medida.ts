import { useCallback, useRef, useState } from 'react';

/**
 * Tamanho do conteúdo de um elemento, atualizado no próprio callback do ResizeObserver, que o
 * navegador já chama no momento de desenhar. Só muda o estado quando o tamanho muda.
 */
export function useMeasure<T extends HTMLElement>(): { ref: (node: T | null) => void; width: number; height: number } {
  const [size, setSize] = useState({ width: 0, height: 0 });
  const observer = useRef<ResizeObserver | null>(null);
  const ref = useCallback((node: T | null) => {
    observer.current?.disconnect();
    observer.current = null;
    if (!node || typeof ResizeObserver === 'undefined') return;
    observer.current = new ResizeObserver((entries) => {
      const rect = entries[0]?.contentRect;
      if (!rect) return;
      const width = Math.round(rect.width);
      const height = Math.round(rect.height);
      setSize((s) => (s.width === width && s.height === height ? s : { width, height }));
    });
    observer.current.observe(node);
  }, []);
  return { ref, width: size.width, height: size.height };
}
