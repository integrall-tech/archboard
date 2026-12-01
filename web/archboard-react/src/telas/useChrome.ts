// Tokens da moldura das telas do pacote, no esquema do hospedeiro (texto secundário com contraste AA).
import { useMemo } from 'react';
import { useMantineTheme } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { themeTokens } from '../tema/tokens';
import type { ThemeTokens } from '../contrato/widget';

export function useChrome(): ThemeTokens {
  const mantine = useMantineTheme();
  const { hostScheme } = useArchBoard();
  return useMemo(() => themeTokens(mantine, hostScheme), [mantine, hostScheme]);
}
