// Altura que cabe na janela a partir do topo do elemento: o painel rola por dentro em vez de alongar a
// página. Medida, e não um número fixo, porque a tela vive dentro do layout do hospedeiro.
import { useCallback, useEffect, useState } from 'react';

/** Altura mínima: em janela muito baixa, o painel não encolhe até sumir. */
export const ALTURA_MINIMA = 240;

export function useAlturaVisivel(margem = 16) {
  const [no, setNo] = useState<HTMLElement | null>(null);
  const [altura, setAltura] = useState<number | undefined>(undefined);
  const medir = useCallback(() => {
    if (!no) return;
    // Topo de quando o painel está grudado (sticky): o menor entre a posição atual e a margem.
    const topo = Math.max(margem, Math.min(no.getBoundingClientRect().top, window.innerHeight));
    setAltura(Math.max(ALTURA_MINIMA, Math.floor(window.innerHeight - topo - margem)));
  }, [no, margem]);
  useEffect(() => {
    medir();
    window.addEventListener('resize', medir);
    return () => window.removeEventListener('resize', medir);
  }, [medir]);
  return { ref: setNo, altura };
}
