// Cores dos botões cheios do editor. O tom 6 do Mantine (padrão) com texto branco fica abaixo do contraste
// AA (4,5:1); o editor usa o tom 8 da cor primária do hospedeiro, e autoContrast nas cores claras.
import { useMantineTheme } from '@mantine/core';

/** Cor primária do hospedeiro num tom com texto legível. */
export function useStrongColor(): string {
  return `${useMantineTheme().primaryColor}.8`;
}

/** Ação destrutiva (restaurar, reverter, excluir): o tom 9, porque o 8 fica em ~4,4:1 sobre branco. */
export const DANGER = 'red.9';
