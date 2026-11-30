// Atualização automática (tarefa 3.4; spec viewer, "Atualização automática"). Recarrega no intervalo
// do painel e pausa com a aba oculta: nenhuma chamada enquanto oculta e, ao voltar, uma só, se algum
// ciclo venceu nesse meio-tempo.
import { useEffect, useRef } from 'react';

export function startAutoRefresh(intervalSeconds: number | undefined, refresh: () => void, doc: Document = document): () => void {
  if (!intervalSeconds || !Number.isFinite(intervalSeconds) || intervalSeconds <= 0) return () => {};
  let pending = false;
  const timer = setInterval(() => {
    if (doc.hidden) pending = true;
    else refresh();
  }, intervalSeconds * 1000);
  const onVisibility = () => {
    if (!doc.hidden && pending) {
      pending = false;
      refresh();
    }
  };
  doc.addEventListener('visibilitychange', onVisibility);
  return () => {
    clearInterval(timer);
    doc.removeEventListener('visibilitychange', onVisibility);
  };
}

export function useAutoRefresh(intervalSeconds: number | undefined, refresh: () => void): void {
  const ref = useRef(refresh);
  ref.current = refresh;
  useEffect(() => startAutoRefresh(intervalSeconds, () => ref.current()), [intervalSeconds]);
}
